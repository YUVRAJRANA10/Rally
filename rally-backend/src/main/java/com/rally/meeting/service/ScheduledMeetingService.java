package com.rally.meeting.service;

import com.rally.auth.domain.User;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.EmailAttachment;
import com.rally.auth.service.EmailSender;
import com.rally.auth.service.MailConfigProperties;
import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.dto.MemberResponse;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.meeting.domain.ScheduledMeeting;
import com.rally.meeting.domain.ScheduledMeetingStatus;
import com.rally.meeting.dto.CreateMeetingRequest;
import com.rally.meeting.dto.CreateScheduledMeetingRequest;
import com.rally.meeting.dto.JoinMeetingResponse;
import com.rally.meeting.dto.ScheduledMeetingResponse;
import com.rally.meeting.repository.ScheduledMeetingRepository;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.workspace.service.ActivityService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class ScheduledMeetingService {

    private static final Logger log = LoggerFactory.getLogger(ScheduledMeetingService.class);
    private static final int DEFAULT_DURATION_MINUTES = 30;
    private static final DateTimeFormatter EMAIL_TIME_FORMAT =
            DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final ScheduledMeetingRepository scheduledMeetingRepository;
    private final MeetingService meetingService;
    private final RallyQueryService rallyQueryService;
    private final MembershipService membershipService;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ActivityService activityService;
    private final DiscordWebhookService discordWebhookService;
    private final UserRepository userRepository;
    private final ObjectProvider<EmailSender> emailSenderProvider;
    private final MailConfigProperties mailConfig;
    private final CalendarIcsBuilder calendarIcsBuilder;
    private final ExecutorService emailDispatchExecutor;

    public ScheduledMeetingService(
            ScheduledMeetingRepository scheduledMeetingRepository,
            MeetingService meetingService,
            RallyQueryService rallyQueryService,
            MembershipService membershipService,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            NotificationService notificationService,
            ActivityService activityService,
            DiscordWebhookService discordWebhookService,
            UserRepository userRepository,
            ObjectProvider<EmailSender> emailSenderProvider,
            MailConfigProperties mailConfig,
            CalendarIcsBuilder calendarIcsBuilder) {
        this.scheduledMeetingRepository = scheduledMeetingRepository;
        this.meetingService = meetingService;
        this.rallyQueryService = rallyQueryService;
        this.membershipService = membershipService;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.activityService = activityService;
        this.discordWebhookService = discordWebhookService;
        this.userRepository = userRepository;
        this.emailSenderProvider = emailSenderProvider;
        this.mailConfig = mailConfig;
        this.calendarIcsBuilder = calendarIcsBuilder;
        this.emailDispatchExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "rally-meeting-email");
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    void shutdownExecutor() {
        emailDispatchExecutor.shutdown();
    }

    @Transactional(readOnly = true)
    public List<ScheduledMeetingResponse> listScheduledMeetings(UUID rallyId, UUID currentUserId) {
        boolean isOwner = rallyAuthorizationService.isOwner(rallyId, currentUserId);
        List<ScheduledMeeting> rows = scheduledMeetingRepository.findAllByRallyIdOrderByScheduledAtAsc(rallyId).stream()
                .filter(sm -> sm.getStatus() == ScheduledMeetingStatus.SCHEDULED)
                .toList();
        return toResponses(rows, currentUserId, isOwner);
    }

    @Transactional
    public ScheduledMeetingResponse scheduleMeeting(
            UUID rallyId,
            UUID creatorId,
            CreateScheduledMeetingRequest request) {
        rallyQueryService.assertWorkspaceWritable(rallyId);

        Instant scheduledAt = request.scheduledAt();
        if (scheduledAt == null || !scheduledAt.isAfter(Instant.now().minusSeconds(60))) {
            throw new BadRequestException("Meeting time must be in the future.");
        }

        String normalizedTitle = request.title().trim();
        String normalizedNotes = StringUtils.hasText(request.notes()) ? request.notes().trim() : null;
        int durationMinutes = request.durationMinutes() != null
                ? request.durationMinutes()
                : DEFAULT_DURATION_MINUTES;

        ScheduledMeeting saved = scheduledMeetingRepository.saveAndFlush(new ScheduledMeeting(
                rallyId,
                creatorId,
                normalizedTitle,
                normalizedNotes,
                scheduledAt,
                durationMinutes
        ));

        boolean isOwner = rallyAuthorizationService.isOwner(rallyId, creatorId);
        String creatorName = profileService.getDisplayName(creatorId);
        String rallyTitle = rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))
                .getOrDefault(rallyId, "Rally Workspace");

        activityService.recordEvent(
                rallyId,
                creatorId,
                "MEETING_SCHEDULED",
                creatorName + " scheduled meeting \"" + normalizedTitle + "\"",
                Map.of(
                        "scheduledMeetingId", saved.getId().toString(),
                        "title", normalizedTitle,
                        "scheduledAt", scheduledAt.toString()
                )
        );

        List<MemberResponse> activeMembers = membershipService.getActiveMembers(rallyId);
        for (MemberResponse member : activeMembers) {
            if (!member.userId().equals(creatorId)) {
                notificationService.createNotification(
                        member.userId(),
                        rallyId,
                        NotificationType.MEETING_SCHEDULED,
                        "Meeting scheduled in " + rallyTitle,
                        creatorName + " scheduled \"" + normalizedTitle + "\" (" + EMAIL_TIME_FORMAT.format(scheduledAt) + ").",
                        Map.of(
                                "scheduledMeetingId", saved.getId().toString(),
                                "title", normalizedTitle,
                                "scheduledAt", scheduledAt.toString()
                        )
                );
            }
        }

        discordWebhookService.notifyMeetingScheduled(
                rallyId,
                rallyTitle,
                normalizedTitle,
                scheduledAt,
                durationMinutes,
                creatorName
        );

        boolean shouldSendEmails = request.notifyByEmail() == null || request.notifyByEmail();
        if (shouldSendEmails) {
            dispatchCalendarEmailsPostCommit(saved, rallyTitle, creatorName, activeMembers);
        }

        return toSingleResponse(saved, creatorId, isOwner);
    }

    @Transactional
    public JoinMeetingResponse startScheduledMeeting(UUID rallyId, UUID scheduledId, UUID currentUserId) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        ScheduledMeeting scheduled = scheduledMeetingRepository.findByIdAndRallyIdForUpdate(scheduledId, rallyId)
                .orElseThrow(() -> new NotFoundException("Scheduled meeting not found: " + scheduledId));

        if (scheduled.getStatus() != ScheduledMeetingStatus.SCHEDULED) {
            throw new ConflictException("This scheduled meeting is already " + scheduled.getStatus().name().toLowerCase());
        }

        JoinMeetingResponse started = meetingService.startMeeting(
                rallyId,
                currentUserId,
                new CreateMeetingRequest(scheduled.getTitle())
        );
        scheduled.markStarted(started.meeting().id());
        scheduledMeetingRepository.saveAndFlush(scheduled);
        return started;
    }

    @Transactional
    public void cancelScheduledMeeting(UUID rallyId, UUID scheduledId, UUID currentUserId) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        ScheduledMeeting scheduled = scheduledMeetingRepository.findByIdAndRallyIdForUpdate(scheduledId, rallyId)
                .orElseThrow(() -> new NotFoundException("Scheduled meeting not found: " + scheduledId));

        boolean isOwner = rallyAuthorizationService.isOwner(rallyId, currentUserId);
        if (!scheduled.getCreatedBy().equals(currentUserId) && !isOwner) {
            throw new ForbiddenException("Only the organizer or Rally owner can cancel this scheduled meeting");
        }
        if (scheduled.getStatus() != ScheduledMeetingStatus.SCHEDULED) {
            throw new ConflictException("Only upcoming scheduled meetings can be cancelled");
        }

        scheduled.markCancelled();
        scheduledMeetingRepository.saveAndFlush(scheduled);

        String actorName = profileService.getDisplayName(currentUserId);
        activityService.recordEvent(
                rallyId,
                currentUserId,
                "MEETING_CANCELLED",
                actorName + " cancelled scheduled meeting \"" + scheduled.getTitle() + "\"",
                Map.of("scheduledMeetingId", scheduled.getId().toString())
        );
    }

    @Transactional(readOnly = true)
    public IcsDownloadPayload buildIcsDownload(UUID rallyId, UUID scheduledId) {
        ScheduledMeeting scheduled = scheduledMeetingRepository.findByIdAndRallyId(scheduledId, rallyId)
                .orElseThrow(() -> new NotFoundException("Scheduled meeting not found: " + scheduledId));

        String rallyTitle = rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))
                .getOrDefault(rallyId, "Rally Workspace");
        String meetingsUrl = mailConfig.getAppBaseUrl() + "/rallies/" + rallyId + "/workspace/meetings";
        String summary = rallyTitle + ": " + scheduled.getTitle();
        String description = buildIcsDescription(scheduled.getNotes(), meetingsUrl);

        String icsContent = calendarIcsBuilder.buildMeetingIcs(
                scheduled.getId().toString(),
                summary,
                description,
                meetingsUrl,
                scheduled.getScheduledAt(),
                scheduled.getDurationMinutes()
        );
        String safeFile = "rally-meeting-" + scheduled.getId().toString().substring(0, 8) + ".ics";
        return new IcsDownloadPayload(safeFile, icsContent);
    }

    private void dispatchCalendarEmailsPostCommit(
            ScheduledMeeting scheduled,
            String rallyTitle,
            String creatorName,
            List<MemberResponse> activeMembers) {
        EmailSender emailSender = emailSenderProvider.getIfAvailable();
        if (emailSender == null || !emailSender.isConfigured() || activeMembers.isEmpty()) {
            return;
        }

        Set<UUID> memberUserIds = new HashSet<>();
        for (MemberResponse member : activeMembers) {
            memberUserIds.add(member.userId());
        }
        List<String> recipientEmails = userRepository.findAllByIdInAndActiveTrue(memberUserIds).stream()
                .map(User::getEmail)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        if (recipientEmails.isEmpty()) {
            return;
        }

        String meetingsUrl = mailConfig.getAppBaseUrl() + "/rallies/" + scheduled.getRallyId() + "/workspace/meetings";
        String summary = rallyTitle + ": " + scheduled.getTitle();
        String fullDescription = buildIcsDescription(scheduled.getNotes(), meetingsUrl);
        String ics = calendarIcsBuilder.buildMeetingIcs(
                scheduled.getId().toString(),
                summary,
                fullDescription,
                meetingsUrl,
                scheduled.getScheduledAt(),
                scheduled.getDurationMinutes()
        );
        String googleCalendarUrl = calendarIcsBuilder.buildGoogleCalendarUrl(
                summary,
                fullDescription,
                meetingsUrl,
                scheduled.getScheduledAt(),
                scheduled.getDurationMinutes()
        );
        EmailAttachment icsAttachment = new EmailAttachment(
                "rally-meeting.ics",
                Base64.getEncoder().encodeToString(ics.getBytes(StandardCharsets.UTF_8))
        );

        String formattedTime = EMAIL_TIME_FORMAT.format(scheduled.getScheduledAt());
        String subject = "Rally Meeting Invite: " + scheduled.getTitle() + " (" + rallyTitle + ")";
        String textBody = buildEmailText(rallyTitle, scheduled.getTitle(), scheduled.getNotes(),
                formattedTime, scheduled.getDurationMinutes(), creatorName, meetingsUrl, googleCalendarUrl);
        String htmlBody = buildEmailHtml(rallyTitle, scheduled.getTitle(), scheduled.getNotes(),
                formattedTime, scheduled.getDurationMinutes(), creatorName, meetingsUrl, googleCalendarUrl);

        Runnable sendTask = () -> {
            if (emailDispatchExecutor.isShutdown()) {
                return;
            }
            emailDispatchExecutor.execute(() -> {
                for (String toEmail : recipientEmails) {
                    try {
                        emailSender.sendEmail(toEmail, subject, textBody, htmlBody, List.of(icsAttachment));
                    } catch (Exception ex) {
                        log.warn("Best-effort meeting email invite failed for {}: {}", toEmail, ex.getMessage());
                    }
                }
            });
        };

        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendTask.run();
                }
            });
        } else {
            sendTask.run();
        }
    }

    private String buildIcsDescription(String notes, String meetingsUrl) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(notes)) {
            sb.append(notes.trim()).append("\n\n");
        }
        sb.append("Join Rally Workspace Meeting: ").append(meetingsUrl);
        return sb.toString();
    }

    private String buildEmailText(
            String rallyTitle,
            String meetingTitle,
            String notes,
            String formattedTime,
            int durationMinutes,
            String creatorName,
            String meetingsUrl,
            String googleCalendarUrl) {
        StringBuilder sb = new StringBuilder();
        sb.append(creatorName).append(" scheduled a team meeting in ").append(rallyTitle).append(".\n\n");
        sb.append("Topic: ").append(meetingTitle).append("\n");
        sb.append("When: ").append(formattedTime).append(" (").append(durationMinutes).append(" min)\n");
        if (StringUtils.hasText(notes)) {
            sb.append("Agenda / Notes:\n").append(notes.trim()).append("\n\n");
        }
        sb.append("Open Workspace Meetings: ").append(meetingsUrl).append("\n");
        sb.append("Add to Google Calendar: ").append(googleCalendarUrl).append("\n");
        sb.append("\nAn .ics calendar invite file is attached.");
        return sb.toString();
    }

    private String buildEmailHtml(
            String rallyTitle,
            String meetingTitle,
            String notes,
            String formattedTime,
            int durationMinutes,
            String creatorName,
            String meetingsUrl,
            String googleCalendarUrl) {
        String safeRally = HtmlUtils.htmlEscape(rallyTitle);
        String safeTitle = HtmlUtils.htmlEscape(meetingTitle);
        String safeCreator = HtmlUtils.htmlEscape(creatorName);
        String safeTime = HtmlUtils.htmlEscape(formattedTime);
        String safeMeetingsUrl = HtmlUtils.htmlEscape(meetingsUrl);
        String safeGcalUrl = HtmlUtils.htmlEscape(googleCalendarUrl);
        String notesHtml = StringUtils.hasText(notes)
                ? "<p style=\"margin:12px 0;color:#4a4f4b;white-space:pre-line\">"
                        + HtmlUtils.htmlEscape(notes.trim()) + "</p>"
                : "";

        return "<div style=\"font-family:Inter,Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;background:#faf8f3;border:1px solid #e6dfd1;border-radius:12px;color:#1d241f\">"
                + "<div style=\"font-size:12px;font-weight:700;letter-spacing:0.06em;color:#0d3b2e;text-transform:uppercase\">Rally Workspace · Meeting Invite</div>"
                + "<h2 style=\"margin:8px 0 6px;font-size:22px;color:#1d241f\">" + safeTitle + "</h2>"
                + "<p style=\"margin:0 0 14px;color:#525852\"><strong>" + safeCreator + "</strong> scheduled a meeting in <strong>" + safeRally + "</strong>.</p>"
                + "<div style=\"padding:12px 14px;background:#ffffff;border:1px solid #e6dfd1;border-radius:8px;margin-bottom:14px\">"
                + "<div><strong>When:</strong> " + safeTime + "</div>"
                + "<div style=\"margin-top:4px\"><strong>Duration:</strong> " + durationMinutes + " minutes</div>"
                + "</div>"
                + notesHtml
                + "<div style=\"margin-top:18px\">"
                + "<a href=\"" + safeMeetingsUrl + "\" style=\"display:inline-block;padding:10px 16px;background:#0d3b2e;color:#ffffff;text-decoration:none;border-radius:999px;font-weight:600;margin-right:8px\">Open Rally Meeting Room</a>"
                + "<a href=\"" + safeGcalUrl + "\" style=\"display:inline-block;padding:10px 16px;background:#ffffff;color:#0d3b2e;border:1px solid #0d3b2e;text-decoration:none;border-radius:999px;font-weight:600\">Add to Google Calendar</a>"
                + "</div>"
                + "<p style=\"margin-top:16px;font-size:12px;color:#6c726d\">An .ics calendar attachment is included for Outlook, Apple Calendar, and Google Calendar.</p>"
                + "</div>";
    }

    private ScheduledMeetingResponse toSingleResponse(ScheduledMeeting entity, UUID currentUserId, boolean isOwner) {
        return toResponses(List.of(entity), currentUserId, isOwner).get(0);
    }

    private List<ScheduledMeetingResponse> toResponses(
            List<ScheduledMeeting> items,
            UUID currentUserId,
            boolean isOwner) {
        if (items.isEmpty()) {
            return List.of();
        }
        Set<UUID> userIds = new HashSet<>();
        for (ScheduledMeeting item : items) {
            userIds.add(item.getCreatedBy());
        }
        var identities = profileService.getIdentitySummariesByUserIds(userIds);
        return items.stream()
                .map(sm -> {
                    var creator = identities.get(sm.getCreatedBy());
                    boolean canManage = sm.getCreatedBy().equals(currentUserId) || isOwner;
                    return new ScheduledMeetingResponse(
                            sm.getId(),
                            sm.getRallyId(),
                            sm.getCreatedBy(),
                            creator != null ? creator.displayName() : "Unknown",
                            creator != null ? creator.username() : null,
                            creator != null ? creator.avatarUrl() : null,
                            sm.getTitle(),
                            sm.getNotes(),
                            sm.getScheduledAt(),
                            sm.getDurationMinutes(),
                            sm.getStatus(),
                            sm.getStartedMeetingId(),
                            canManage,
                            sm.getCreatedAt(),
                            sm.getUpdatedAt()
                    );
                })
                .toList();
    }

    public record IcsDownloadPayload(String filename, String content) {
    }
}
