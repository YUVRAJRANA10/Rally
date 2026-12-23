package com.rally.integration.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.service.MailConfigProperties;
import com.rally.integration.domain.RallyDiscordWebhook;
import com.rally.integration.dto.DiscordStatusResponse;
import com.rally.integration.dto.DiscordWebhookResponse;
import com.rally.integration.dto.UpsertDiscordWebhookRequest;
import com.rally.integration.repository.RallyDiscordWebhookRepository;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.exception.BadRequestException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DiscordWebhookService {

    private static final Logger log = LoggerFactory.getLogger(DiscordWebhookService.class);
    private static final int RALLY_EVERGREEN_COLOR = 0x0D3B2E;
    private static final Set<String> ALLOWED_DISCORD_HOSTS = Set.of(
            "discord.com",
            "discordapp.com",
            "ptb.discord.com",
            "canary.discord.com"
    );
    private static final Pattern WEBHOOK_PATH_PATTERN =
            Pattern.compile("^/api/webhooks/(\\d{10,30})/([A-Za-z0-9._-]{10,150})/?$");
    private static final DateTimeFormatter UTC_DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final RallyDiscordWebhookRepository webhookRepository;
    private final RallyQueryService rallyQueryService;
    private final DiscordWebhookHttpClient webhookHttpClient;
    private final MailConfigProperties mailConfig;
    private final ObjectMapper objectMapper;
    private final ExecutorService dispatchExecutor;

    public DiscordWebhookService(
            RallyDiscordWebhookRepository webhookRepository,
            RallyQueryService rallyQueryService,
            DiscordWebhookHttpClient webhookHttpClient,
            MailConfigProperties mailConfig,
            ObjectMapper objectMapper) {
        this.webhookRepository = webhookRepository;
        this.rallyQueryService = rallyQueryService;
        this.webhookHttpClient = webhookHttpClient;
        this.mailConfig = mailConfig;
        this.objectMapper = objectMapper;
        this.dispatchExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "rally-discord-webhook");
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    void shutdownExecutor() {
        dispatchExecutor.shutdown();
    }

    @Transactional(readOnly = true)
    public DiscordWebhookResponse getConfig(UUID rallyId) {
        return webhookRepository.findById(rallyId)
                .map(this::toResponse)
                .orElseGet(DiscordWebhookResponse::unconfigured);
    }

    @Transactional(readOnly = true)
    public DiscordStatusResponse getMemberStatus(UUID rallyId) {
        return webhookRepository.findById(rallyId)
                .map(entity -> new DiscordStatusResponse(
                        true,
                        entity.isEnabled(),
                        entity.isNotifyApplications(),
                        entity.isNotifyMembers(),
                        entity.isNotifyTasks(),
                        entity.isNotifyMeetings()
                ))
                .orElseGet(DiscordStatusResponse::unconfigured);
    }

    @Transactional
    public DiscordWebhookResponse upsertConfig(UUID rallyId, UUID ownerId, UpsertDiscordWebhookRequest request) {
        rallyQueryService.assertWorkspaceWritable(rallyId);

        RallyDiscordWebhook existing = webhookRepository.findById(rallyId).orElse(null);
        String resolvedUrl;
        if (StringUtils.hasText(request.webhookUrl())) {
            resolvedUrl = validateAndNormalizeWebhookUrl(request.webhookUrl());
        } else if (existing != null) {
            resolvedUrl = existing.getWebhookUrl();
        } else {
            throw new BadRequestException("Discord webhook URL is required.");
        }

        boolean enabled = request.enabled() != null
                ? request.enabled()
                : (existing == null || existing.isEnabled());
        boolean notifyApplications = request.notifyApplications() != null
                ? request.notifyApplications()
                : (existing == null || existing.isNotifyApplications());
        boolean notifyMembers = request.notifyMembers() != null
                ? request.notifyMembers()
                : (existing == null || existing.isNotifyMembers());
        boolean notifyTasks = request.notifyTasks() != null
                ? request.notifyTasks()
                : (existing == null || existing.isNotifyTasks());
        boolean notifyMeetings = request.notifyMeetings() != null
                ? request.notifyMeetings()
                : (existing == null || existing.isNotifyMeetings());

        RallyDiscordWebhook entity = existing != null
                ? existing
                : new RallyDiscordWebhook(
                        rallyId,
                        resolvedUrl,
                        enabled,
                        notifyApplications,
                        notifyMembers,
                        notifyTasks,
                        notifyMeetings,
                        ownerId
                );
        entity.updateConfig(
                resolvedUrl,
                enabled,
                notifyApplications,
                notifyMembers,
                notifyTasks,
                notifyMeetings,
                ownerId
        );

        RallyDiscordWebhook saved = webhookRepository.saveAndFlush(entity);
        return toResponse(saved);
    }

    @Transactional
    public void deleteConfig(UUID rallyId) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        webhookRepository.deleteByRallyId(rallyId);
    }

    @Transactional(readOnly = true)
    public void sendTestMessage(UUID rallyId) {
        RallyDiscordWebhook config = webhookRepository.findById(rallyId)
                .orElseThrow(() -> new BadRequestException("Connect and save a Discord webhook URL first."));

        String rallyTitle = rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))
                .getOrDefault(rallyId, "Rally Workspace");

        String jsonPayload = buildEmbedPayload(
                "Rally Webhook Connected",
                "Test ping from **" + rallyTitle + "**. Team updates from Rally will arrive in this channel.",
                workspaceOverviewUrl(rallyId),
                List.of(
                        field("Status", config.isEnabled() ? "Active" : "Paused", true),
                        field("Events", summarizeEnabledEvents(config), true)
                )
        );
        webhookHttpClient.postJson(config.getWebhookUrl(), jsonPayload);
    }

    @Transactional(readOnly = true)
    public void notifyApplicationReceived(
            UUID rallyId,
            String rallyTitle,
            String applicantName,
            String roleTitle,
            boolean viaInviteLink) {
        RallyDiscordWebhook config = webhookRepository.findById(rallyId).orElse(null);
        if (config == null || !config.isEnabled() || !config.isNotifyApplications()) {
            return;
        }
        String description = viaInviteLink
                ? "**" + applicantName + "** requested to join **" + rallyTitle + "** via a shareable invite link."
                : "**" + applicantName + "** applied to join **" + rallyTitle + "**.";
        List<Map<String, Object>> fields = new ArrayList<>();
        if (StringUtils.hasText(roleTitle)) {
            fields.add(field("Role", roleTitle, true));
        }
        fields.add(field("Source", viaInviteLink ? "Invite Link" : "Public Application", true));

        String json = buildEmbedPayload(
                viaInviteLink ? "New Join Request Received" : "New Application Received",
                description,
                appUrl("/rallies/" + rallyId + "/applications"),
                fields
        );
        schedulePostCommit(config.getWebhookUrl(), json);
    }

    @Transactional(readOnly = true)
    public void notifyMemberJoined(UUID rallyId, String rallyTitle, String memberName, String sourceLabel) {
        RallyDiscordWebhook config = webhookRepository.findById(rallyId).orElse(null);
        if (config == null || !config.isEnabled() || !config.isNotifyMembers()) {
            return;
        }
        String json = buildEmbedPayload(
                "Teammate Joined Rally",
                "**" + memberName + "** joined **" + rallyTitle + "**.",
                workspaceOverviewUrl(rallyId),
                List.of(field("Via", sourceLabel, true))
        );
        schedulePostCommit(config.getWebhookUrl(), json);
    }

    @Transactional(readOnly = true)
    public void notifyTaskAssigned(
            UUID rallyId,
            String rallyTitle,
            String taskTitle,
            String priorityLabel,
            String assigneeName,
            String githubUrl) {
        if (!StringUtils.hasText(assigneeName)) {
            return;
        }
        RallyDiscordWebhook config = webhookRepository.findById(rallyId).orElse(null);
        if (config == null || !config.isEnabled() || !config.isNotifyTasks()) {
            return;
        }
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(field("Assigned To", assigneeName, true));
        if (StringUtils.hasText(priorityLabel)) {
            fields.add(field("Priority", priorityLabel, true));
        }
        if (StringUtils.hasText(githubUrl)) {
            fields.add(field("Linked GitHub", githubUrl, false));
        }
        String json = buildEmbedPayload(
                "Task Assigned in " + rallyTitle,
                "**" + taskTitle + "**",
                appUrl("/rallies/" + rallyId + "/workspace/tasks"),
                fields
        );
        schedulePostCommit(config.getWebhookUrl(), json);
    }

    @Transactional(readOnly = true)
    public void notifyMeetingStarted(
            UUID rallyId,
            String rallyTitle,
            String meetingTitle,
            String starterName) {
        RallyDiscordWebhook config = webhookRepository.findById(rallyId).orElse(null);
        if (config == null || !config.isEnabled() || !config.isNotifyMeetings()) {
            return;
        }
        String json = buildEmbedPayload(
                "Live Meeting Started",
                "**" + starterName + "** started **" + meetingTitle + "** in **" + rallyTitle + "**.",
                appUrl("/rallies/" + rallyId + "/workspace/meetings"),
                List.of(field("Room", "Join live in Workspace → Meetings", false))
        );
        schedulePostCommit(config.getWebhookUrl(), json);
    }

    @Transactional(readOnly = true)
    public void notifyMeetingScheduled(
            UUID rallyId,
            String rallyTitle,
            String meetingTitle,
            Instant scheduledAt,
            int durationMinutes,
            String organizerName) {
        RallyDiscordWebhook config = webhookRepository.findById(rallyId).orElse(null);
        if (config == null || !config.isEnabled() || !config.isNotifyMeetings()) {
            return;
        }
        String json = buildEmbedPayload(
                "Meeting Scheduled in " + rallyTitle,
                "**" + organizerName + "** scheduled **" + meetingTitle + "**.",
                appUrl("/rallies/" + rallyId + "/workspace/meetings"),
                List.of(
                        field("When", UTC_DISPLAY_FORMAT.format(scheduledAt), true),
                        field("Duration", durationMinutes + " min", true)
                )
        );
        schedulePostCommit(config.getWebhookUrl(), json);
    }

    public String validateAndNormalizeWebhookUrl(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            throw new BadRequestException("Discord webhook URL is required.");
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Invalid Discord webhook URL syntax.");
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("Discord webhook URL must use https://.");
        }
        if (StringUtils.hasText(uri.getUserInfo())) {
            throw new BadRequestException("Discord webhook URL must not contain credentials.");
        }
        if (uri.getPort() != -1 && uri.getPort() != 443) {
            throw new BadRequestException("Discord webhook URL must use standard HTTPS port.");
        }
        String host = uri.getHost();
        if (!StringUtils.hasText(host) || !ALLOWED_DISCORD_HOSTS.contains(host.toLowerCase(Locale.ROOT))) {
            throw new BadRequestException("Only official Discord webhook URLs (discord.com/api/webhooks/...) are allowed.");
        }
        if (StringUtils.hasText(uri.getQuery()) || StringUtils.hasText(uri.getFragment())) {
            throw new BadRequestException("Discord webhook URL must not contain query parameters or fragments.");
        }

        String path = uri.getPath();
        Matcher matcher = path != null ? WEBHOOK_PATH_PATTERN.matcher(path) : null;
        if (matcher == null || !matcher.matches()) {
            throw new BadRequestException("Enter a valid Discord webhook URL ending in /api/webhooks/{id}/{token}.");
        }

        String webhookId = matcher.group(1);
        String webhookToken = matcher.group(2);
        return "https://" + host.toLowerCase(Locale.ROOT) + "/api/webhooks/" + webhookId + "/" + webhookToken;
    }

    public String maskWebhookUrl(String normalizedUrl) {
        if (!StringUtils.hasText(normalizedUrl)) {
            return null;
        }
        int lastSlash = normalizedUrl.lastIndexOf('/');
        if (lastSlash < 0 || lastSlash + 1 >= normalizedUrl.length()) {
            return "••••••••";
        }
        String prefix = normalizedUrl.substring(0, lastSlash + 1);
        String token = normalizedUrl.substring(lastSlash + 1);
        String tail = token.length() > 4 ? token.substring(token.length() - 4) : "";
        return prefix + "••••••••" + tail;
    }

    private DiscordWebhookResponse toResponse(RallyDiscordWebhook entity) {
        return new DiscordWebhookResponse(
                true,
                maskWebhookUrl(entity.getWebhookUrl()),
                entity.isEnabled(),
                entity.isNotifyApplications(),
                entity.isNotifyMembers(),
                entity.isNotifyTasks(),
                entity.isNotifyMeetings(),
                entity.getUpdatedAt()
        );
    }

    private void schedulePostCommit(String webhookUrl, String jsonPayload) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submitAsync(webhookUrl, jsonPayload);
                }
            });
        } else {
            submitAsync(webhookUrl, jsonPayload);
        }
    }

    private void submitAsync(String webhookUrl, String jsonPayload) {
        if (dispatchExecutor.isShutdown()) {
            return;
        }
        dispatchExecutor.execute(() -> {
            try {
                webhookHttpClient.postJson(webhookUrl, jsonPayload);
            } catch (Exception ex) {
                log.warn("Best-effort Discord webhook dispatch failed: {}", ex.getMessage());
            }
        });
    }

    private String buildEmbedPayload(
            String title,
            String description,
            String url,
            List<Map<String, Object>> fields) {
        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", title);
        embed.put("description", description);
        embed.put("url", url);
        embed.put("color", RALLY_EVERGREEN_COLOR);
        embed.put("timestamp", Instant.now().toString());
        if (fields != null && !fields.isEmpty()) {
            embed.put("fields", fields);
        }
        embed.put("footer", Map.of("text", "Rally Workspace"));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", "Rally");
        body.put("embeds", List.of(embed));
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize Discord webhook payload", ex);
        }
    }

    private Map<String, Object> field(String name, String value, boolean inline) {
        return Map.of("name", name, "value", value, "inline", inline);
    }

    private String summarizeEnabledEvents(RallyDiscordWebhook config) {
        List<String> enabledEvents = new ArrayList<>();
        if (config.isNotifyApplications()) enabledEvents.add("Applications");
        if (config.isNotifyMembers()) enabledEvents.add("Members");
        if (config.isNotifyTasks()) enabledEvents.add("Tasks");
        if (config.isNotifyMeetings()) enabledEvents.add("Meetings");
        return enabledEvents.isEmpty() ? "None" : String.join(", ", enabledEvents);
    }

    private String workspaceOverviewUrl(UUID rallyId) {
        return appUrl("/rallies/" + rallyId + "/workspace");
    }

    private String appUrl(String path) {
        return mailConfig.getAppBaseUrl() + path;
    }
}
