package com.rally.roadmap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.EmailSender;
import com.rally.github.dto.GitHubRepoOverviewResponse;
import com.rally.github.dto.GitHubRepoOverviewResponse.GitHubIssueItem;
import com.rally.github.service.GitHubApiClient;
import com.rally.integration.dto.UpsertDiscordWebhookRequest;
import com.rally.integration.repository.RallyDiscordWebhookRepository;
import com.rally.integration.service.DiscordWebhookHttpClient;
import com.rally.meeting.dto.CreateScheduledMeetingRequest;
import com.rally.meeting.repository.MeetingRepository;
import com.rally.meeting.repository.ScheduledMeetingRepository;
import com.rally.meeting.service.LiveKitRoomClient;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.StarterTaskRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.task.domain.TaskPriority;
import com.rally.task.dto.CreateTaskRequest;
import com.rally.task.repository.TaskRepository;
import com.rally.workspace.repository.ActivityRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rally.livekit.url=wss://rally-test.livekit.cloud",
        "rally.livekit.api-key=APIRallyTest",
        "rally.livekit.api-secret=rally-test-livekit-secret-key-at-least-32-bytes"
})
class RoadmapFeaturesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private DiscordWebhookHttpClient discordWebhookHttpClient;

    @MockitoBean
    private GitHubApiClient gitHubApiClient;

    @MockitoBean
    private LiveKitRoomClient liveKitRoomClient;

    @MockitoBean
    private EmailSender emailSender;

    @Autowired
    private ScheduledMeetingRepository scheduledMeetingRepository;
    @Autowired
    private MeetingRepository meetingRepository;
    @Autowired
    private RallyDiscordWebhookRepository discordWebhookRepository;
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private ActivityRepository activityRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private InvitationRepository invitationRepository;
    @Autowired
    private MembershipRepository membershipRepository;
    @Autowired
    private RallyRepository rallyRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private ProfileRepository profileRepository;
    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        reset(discordWebhookHttpClient, gitHubApiClient, liveKitRoomClient, emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        scheduledMeetingRepository.deleteAll();
        meetingRepository.deleteAll();
        discordWebhookRepository.deleteAll();
        taskRepository.deleteAll();
        activityRepository.deleteAll();
        notificationRepository.deleteAll();
        invitationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Kickoff starter tasks seed workspace TODO items on Rally creation")
    void createRallySeedsStarterTasks() throws Exception {
        UserSession owner = register("kickoff@example.com", "Kickoff Owner");

        CreateRallyRequest req = new CreateRallyRequest(
                "Hackathon Kit Build",
                "Testing kickoff template starter tasks seeding flow cleanly.",
                RallyCategory.HACKATHON,
                4,
                null,
                null,
                true,
                List.of(),
                null,
                "https://github.com/rally/kit",
                null,
                List.of(
                        new StarterTaskRequest("Lock MVP scope", "Define judging path", TaskPriority.HIGH),
                        new StarterTaskRequest("Wire API auth", null, TaskPriority.MEDIUM)
                )
        );

        MvcResult created = mockMvc.perform(post("/api/v1/rallies")
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        String rallyId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/tasks", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].title", hasItem("Lock MVP scope")))
                .andExpect(jsonPath("$[*].priority", hasItem("HIGH")));
    }

    @Test
    @DisplayName("Discord integration enforces owner-only access, masks secret URL, pings, and dispatches task events")
    void discordWebhookLifecycleAndSecurity() throws Exception {
        UserSession owner = register("dc-owner@example.com", "Discord Owner");
        UserSession member = register("dc-member@example.com", "Discord Member");
        String rallyId = createRally(owner.cookie(), "Discord Synced Rally", null);
        inviteAndAccept(owner.cookie(), member.cookie(), rallyId, member.userId());

        // Non-owner cannot view or update webhook settings
        mockMvc.perform(get("/api/v1/rallies/{rallyId}/integrations/discord", rallyId)
                        .cookie(member.cookie()))
                .andExpect(status().isForbidden());

        // SSRF / non-Discord URL rejected
        mockMvc.perform(put("/api/v1/rallies/{rallyId}/integrations/discord", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpsertDiscordWebhookRequest("https://evil.example/api/webhooks/123456789012/abcdefghijkl", true, true, true, true, true))))
                .andExpect(status().isBadRequest());

        String secretToken = "SecretTokenValue9876543210";
        String validWebhook = "https://discord.com/api/webhooks/123456789012345678/" + secretToken;

        mockMvc.perform(put("/api/v1/rallies/{rallyId}/integrations/discord", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpsertDiscordWebhookRequest(validWebhook, true, true, true, true, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured", is(true)))
                .andExpect(jsonPath("$.enabled", is(true)))
                .andExpect(jsonPath("$.maskedUrl", containsString("••••3210")))
                .andExpect(jsonPath("$.maskedUrl", not(containsString(secretToken))));

        // Test ping posts synchronously
        mockMvc.perform(post("/api/v1/rallies/{rallyId}/integrations/discord/test", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isOk());
        verify(discordWebhookHttpClient).postJson(eq(validWebhook), contains("Rally Webhook Connected"));

        // Non-owner active member can check safe boolean status without seeing secret URL
        mockMvc.perform(get("/api/v1/rallies/{rallyId}/integrations/discord/status", rallyId)
                        .cookie(member.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured", is(true)))
                .andExpect(jsonPath("$.enabled", is(true)))
                .andExpect(jsonPath("$.maskedUrl").doesNotExist());

        // Creating an assigned task triggers async post-commit Discord notification
        mockMvc.perform(post("/api/v1/rallies/{rallyId}/tasks", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTaskRequest("Ship Discord alerts", null, TaskPriority.HIGH, member.userId(), null))))
                .andExpect(status().isCreated());
        verify(discordWebhookHttpClient, timeout(2000).atLeastOnce())
                .postJson(eq(validWebhook), contains("Ship Discord alerts"));

        mockMvc.perform(delete("/api/v1/rallies/{rallyId}/integrations/discord", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/integrations/discord", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured", is(false)));
    }

    @Test
    @DisplayName("GitHub-to-task Tier 1 prevents duplicate issue imports and syncs closed state on refresh")
    void githubTaskLinkPreventsDuplicatesAndSyncsState() throws Exception {
        UserSession owner = register("gh-sync@example.com", "GitHub Owner");
        String rallyId = createRally(owner.cookie(), "Repo Task Sync", "https://github.com/acme/rally-sync");

        CreateTaskRequest linkReq = new CreateTaskRequest(
                "#42: Fix login redirect",
                "Imported issue #42",
                TaskPriority.HIGH,
                owner.userId(),
                null,
                "acme/rally-sync",
                42,
                null,
                "https://github.com/acme/rally-sync/issues/42",
                "open"
        );

        mockMvc.perform(post("/api/v1/rallies/{rallyId}/tasks", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.githubIssueNumber", is(42)))
                .andExpect(jsonPath("$.githubState", is("open")));

        // Duplicate import fails with 409 Conflict
        mockMvc.perform(post("/api/v1/rallies/{rallyId}/tasks", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkReq)))
                .andExpect(status().isConflict());

        // GitHub refresh sees issue #42 is no longer open and fetchIssueOrPullState reports closed
        when(gitHubApiClient.fetchRepositoryOverview("acme/rally-sync")).thenReturn(
                new GitHubRepoOverviewResponse(
                        true,
                        "acme/rally-sync",
                        "https://github.com/acme/rally-sync",
                        false,
                        true,
                        null,
                        "acme/rally-sync",
                        "Test repo",
                        "https://github.com/acme/rally-sync",
                        "main",
                        5,
                        1,
                        0,
                        false,
                        "TypeScript",
                        Map.of("TypeScript", 1000L),
                        Instant.now(),
                        List.of(),
                        List.of(),
                        List.<GitHubIssueItem>of()
                )
        );
        when(gitHubApiClient.fetchIssueOrPullState("acme/rally-sync", 42)).thenReturn(Optional.of("closed"));

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/github?refresh=true", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/tasks", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].githubState", is("closed")));
    }

    @Test
    @DisplayName("Scheduled meeting notifies members, sends .ics emails via Resend, serves .ics download, and starts LiveKit room")
    void scheduledMeetingEmailIcsAndStartFlow() throws Exception {
        UserSession owner = register("sched-owner@example.com", "Schedule Owner");
        UserSession member = register("sched-member@example.com", "Schedule Member");
        String rallyId = createRally(owner.cookie(), "Sprint Calendar Rally", null);
        inviteAndAccept(owner.cookie(), member.cookie(), rallyId, member.userId());

        Instant futureAt = Instant.now().plus(2, ChronoUnit.DAYS);
        CreateScheduledMeetingRequest req = new CreateScheduledMeetingRequest(
                "Architecture Walkthrough",
                "Review backend DB schema and deployment checklist",
                futureAt,
                45,
                true
        );

        MvcResult createdRes = mockMvc.perform(post("/api/v1/rallies/{rallyId}/scheduled-meetings", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title", is("Architecture Walkthrough")))
                .andExpect(jsonPath("$.durationMinutes", is(45)))
                .andExpect(jsonPath("$.status", is("SCHEDULED")))
                .andReturn();
        String scheduledId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        // Resend email invites dispatched asynchronously with .ics attachment
        verify(emailSender, timeout(2000).atLeastOnce())
                .sendEmail(eq("sched-member@example.com"), contains("Architecture Walkthrough"), anyString(), anyString(), anyList());

        // Member receives MEETING_SCHEDULED notification
        mockMvc.perform(get("/api/v1/notifications", rallyId)
                        .cookie(member.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].type", hasItem("MEETING_SCHEDULED")));

        // .ics calendar endpoint downloads RFC 5545 event
        mockMvc.perform(get("/api/v1/rallies/{rallyId}/scheduled-meetings/{scheduledId}/ics", rallyId, scheduledId)
                        .cookie(member.cookie()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/calendar")))
                .andExpect(content().string(containsString("SUMMARY:Sprint Calendar Rally: Architecture Walkthrough")));

        // Starting scheduled meeting spins up LiveKit room and removes it from upcoming SCHEDULED list
        mockMvc.perform(post("/api/v1/rallies/{rallyId}/scheduled-meetings/{scheduledId}/start", rallyId, scheduledId)
                        .cookie(member.cookie())
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.meeting.title", is("Architecture Walkthrough")))
                .andExpect(jsonPath("$.livekitToken").isNotEmpty());

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/scheduled-meetings", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private UserSession register(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(email, "Password123!", displayName))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return new UserSession(UUID.fromString(json.get("user").get("id").asText()), res.getResponse().getCookies());
    }

    private String createRally(Cookie[] ownerCookies, String title, String githubRepoUrl) throws Exception {
        CreateRallyRequest req = new CreateRallyRequest(
                title,
                "Building a real-time team workspace and collaborative sprint flow.",
                RallyCategory.STARTUP,
                5,
                null,
                null,
                true,
                List.of(),
                null,
                githubRepoUrl,
                null,
                null
        );
        MvcResult res = mockMvc.perform(post("/api/v1/rallies")
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }

    private void inviteAndAccept(Cookie[] ownerCookies, Cookie[] targetCookies, String rallyId, UUID targetUserId)
            throws Exception {
        MvcResult invRes = mockMvc.perform(post("/api/v1/rallies/{rallyId}/invitations", rallyId)
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(targetUserId, null, "Welcome!", null))))
                .andExpect(status().isCreated())
                .andReturn();
        String invitationId = objectMapper.readTree(invRes.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(patch("/api/v1/invitations/{id}/accept", invitationId)
                        .cookie(targetCookies)
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    private record UserSession(UUID userId, Cookie[] cookie) {
    }
}
