package com.rally.rally;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.AuthActionTokenRepository;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.chat.dto.SendMessageRequest;
import com.rally.chat.repository.MessageRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.domain.Availability;
import com.rally.profile.dto.UpdateProfileRequest;
import com.rally.profile.repository.ProfileRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.RallyMediaRequest;
import com.rally.rally.dto.TransferOwnershipRequest;
import com.rally.rally.dto.UpdateRallyStatusRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.task.domain.TaskPriority;
import com.rally.task.dto.CreateTaskRequest;
import com.rally.task.repository.TaskRepository;
import com.rally.workspace.dto.CreateResourceRequest;
import com.rally.workspace.repository.ActivityRepository;
import com.rally.workspace.repository.ResourceRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RallyLifecycleMediaAndTransferIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RallyService rallyService;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private RallyRepository rallyRepository;

    @Autowired
    private AuthActionTokenRepository authActionTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        messageRepository.deleteAll();
        activityRepository.deleteAll();
        resourceRepository.deleteAll();
        taskRepository.deleteAll();
        notificationRepository.deleteAll();
        invitationRepository.deleteAll();
        applicationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        authActionTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should persist branding logo & showcase media, enforce 5-image limit, transfer ownership, and lock archived workspaces")
    void brandingOwnershipTransferAndArchivedReadOnlyWorkspace() throws Exception {
        AuthPair founder = registerUser("founder-b@example.com", "Founder");
        AuthPair cofounder = registerUser("cofounder-b@example.com", "CoFounder");
        AuthPair outsider = registerUser("outsider-b@example.com", "Outsider");

        // Reject > 5 showcase images with 400
        List<RallyMediaRequest> sixImages = List.of(
                new RallyMediaRequest("https://cdn.example.com/1.png", "1"),
                new RallyMediaRequest("https://cdn.example.com/2.png", "2"),
                new RallyMediaRequest("https://cdn.example.com/3.png", "3"),
                new RallyMediaRequest("https://cdn.example.com/4.png", "4"),
                new RallyMediaRequest("https://cdn.example.com/5.png", "5"),
                new RallyMediaRequest("https://cdn.example.com/6.png", "6")
        );
        mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRallyRequest(
                                "Too Many Slides",
                                "Validation should reject more than five images.",
                                RallyCategory.STARTUP,
                                4,
                                null,
                                null,
                                true,
                                List.of(),
                                null,
                                null,
                                sixImages
                        ))))
                .andExpect(status().isBadRequest());

        // Create Rally with logo, GitHub repo, and 2 showcase images
        String rallyId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRallyRequest(
                                "CrossSense Platform",
                                "Assistive spatial awareness app for independent makers.",
                                RallyCategory.STARTUP,
                                5,
                                null,
                                null,
                                true,
                                List.of(),
                                "https://res.cloudinary.com/demo/image/upload/logo.png",
                                "https://github.com/yuvraj/crosssense",
                                List.of(
                                        new RallyMediaRequest("https://res.cloudinary.com/demo/image/upload/screen1.png", "Dashboard mockup"),
                                        new RallyMediaRequest("https://res.cloudinary.com/demo/image/upload/screen2.png", "Mobile flow")
                                )
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.logoUrl", is("https://res.cloudinary.com/demo/image/upload/logo.png")))
                .andExpect(jsonPath("$.githubRepoUrl", is("https://github.com/yuvraj/crosssense")))
                .andExpect(jsonPath("$.mediaItems", hasSize(2)))
                .andExpect(jsonPath("$.mediaItems[0].caption", is("Dashboard mockup")))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Invite and accept cofounder
        String inviteId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(cofounder.userId(), null, "Come co-lead", null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/v1/invitations/" + inviteId + "/accept")
                        .with(csrf())
                        .cookie(cofounder.accessCookie()))
                .andExpect(status().isOk());

        // Cannot transfer ownership to non-member or by non-owner
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/transfer-ownership")
                        .with(csrf())
                        .cookie(cofounder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferOwnershipRequest(outsider.userId()))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/transfer-ownership")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferOwnershipRequest(outsider.userId()))))
                .andExpect(status().isConflict());

        // Valid ownership transfer updates owner, sends notification, records activity, and switches permissions
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/transfer-ownership")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferOwnershipRequest(cofounder.userId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.id", is(cofounder.userId().toString())));

        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(cofounder.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].type", hasItem("OWNERSHIP_TRANSFERRED")));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/activity")
                        .cookie(cofounder.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].eventType", hasItem("OWNERSHIP_TRANSFERRED")));

        // Previous owner can no longer change status; new owner completes and archives rally
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/status")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.COMPLETED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/status")
                        .with(csrf())
                        .cookie(cofounder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.COMPLETED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")));

        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/status")
                        .with(csrf())
                        .cookie(cofounder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.ARCHIVED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ARCHIVED")));

        // Archived workspace stays readable but blocks task/resource/chat writes with 409
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/workspace")
                        .cookie(founder.accessCookie()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/tasks")
                        .with(csrf())
                        .cookie(cofounder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTaskRequest("Blocked task", null, TaskPriority.MEDIUM, null, null))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(founder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateResourceRequest("Blocked link", "https://example.com", null))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/messages")
                        .with(csrf())
                        .cookie(cofounder.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SendMessageRequest("Should be read-only"))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Should block recruitment past deadline and auto-close expired recruitment")
    void expiredRecruitmentDeadlineGuardsAndSweep() throws Exception {
        AuthPair owner = registerUser("deadline-owner@example.com", "Deadline Owner");
        AuthPair applicant = registerUser("deadline-app@example.com", "Applicant");

        Instant pastDeadline = Instant.now().minus(1, ChronoUnit.HOURS);
        String rallyId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRallyRequest(
                                "Past Deadline Squad",
                                "Testing deadline cutoff enforcement.",
                                RallyCategory.HACKATHON,
                                4,
                                pastDeadline,
                                Instant.now().plus(2, ChronoUnit.DAYS),
                                true,
                                List.of()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Applying after deadline fails with 409
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicant.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitApplicationRequest(null, "Let me join please"))))
                .andExpect(status().isConflict());

        // Scheduled sweep closes open recruitment automatically
        int closedCount = rallyService.closeExpiredRecruitmentDeadlines();
        assertThat(closedCount).isEqualTo(1);

        mockMvc.perform(get("/api/v1/rallies/" + rallyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitmentStatus", is("CLOSED")));

        // Cannot reopen recruitment while deadline remains in the past
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/recruitment")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN))))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Should propagate display name, username, and avatar URL updates immediately across auth, rallies, workspace, and recruitment endpoints")
    void profileUpdatesPropagateEverywhereAcrossProduct() throws Exception {
        AuthPair owner = registerUser("prop-owner@example.com", "Original Name");
        AuthPair applicant = registerUser("prop-applicant@example.com", "Applicant One");

        String rallyId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRallyRequest(
                                "Propagation Check",
                                "Verifying live profile changes across every endpoint.",
                                RallyCategory.OPEN_SOURCE,
                                5,
                                null,
                                null,
                                true,
                                List.of()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/tasks")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTaskRequest("Check task creator", null, TaskPriority.MEDIUM, owner.userId(), null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateResourceRequest("Spec link", "https://example.com/spec", null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/messages")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SendMessageRequest("Hello team"))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicant.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitApplicationRequest(null, "Joining in!"))))
                .andExpect(status().isCreated());

        String ownerAvatar = "https://res.cloudinary.com/demo/image/upload/owner-v2.png";
        String applicantAvatar = "https://res.cloudinary.com/demo/image/upload/applicant-v2.png";

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest(
                                "Updated Owner",
                                "Updated bio",
                                ownerAvatar,
                                null,
                                null,
                                Availability.FULL_TIME,
                                Set.of(),
                                "updated-owner"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl", is(ownerAvatar)));

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(applicant.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest(
                                "Updated Applicant",
                                null,
                                applicantAvatar,
                                null,
                                null,
                                Availability.PART_TIME,
                                Set.of(),
                                "updated-applicant"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/auth/me").cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName", is("Updated Owner")))
                .andExpect(jsonPath("$.username", is("updated-owner")))
                .andExpect(jsonPath("$.avatarUrl", is(ownerAvatar)));

        mockMvc.perform(get("/api/v1/rallies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].owner.displayName", is("Updated Owner")))
                .andExpect(jsonPath("$.content[0].owner.username", is("updated-owner")))
                .andExpect(jsonPath("$.content[0].owner.avatarUrl", is(ownerAvatar)));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId).cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.avatarUrl", is(ownerAvatar)))
                .andExpect(jsonPath("$.members[0].displayName", is("Updated Owner")))
                .andExpect(jsonPath("$.members[0].username", is("updated-owner")))
                .andExpect(jsonPath("$.members[0].avatarUrl", is(ownerAvatar)));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/tasks").cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].createdByDisplayName", is("Updated Owner")))
                .andExpect(jsonPath("$[0].createdByUsername", is("updated-owner")))
                .andExpect(jsonPath("$[0].createdByAvatarUrl", is(ownerAvatar)))
                .andExpect(jsonPath("$[0].assigneeAvatarUrl", is(ownerAvatar)));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/resources").cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].addedByDisplayName", is("Updated Owner")))
                .andExpect(jsonPath("$[0].addedByUsername", is("updated-owner")))
                .andExpect(jsonPath("$[0].addedByAvatarUrl", is(ownerAvatar)));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/messages").cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].senderDisplayName", is("Updated Owner")))
                .andExpect(jsonPath("$.messages[0].senderUsername", is("updated-owner")))
                .andExpect(jsonPath("$.messages[0].senderAvatarUrl", is(ownerAvatar)));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/applications").cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applicantDisplayName", is("Updated Applicant")))
                .andExpect(jsonPath("$[0].applicantUsername", is("updated-applicant")))
                .andExpect(jsonPath("$[0].applicantAvatarUrl", is(applicantAvatar)));
    }

    private AuthPair registerUser(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, "SecurePass123!", displayName))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return new AuthPair(
                UUID.fromString(json.get("user").get("id").asText()),
                res.getResponse().getCookie("rally_access_token")
        );
    }

    private record AuthPair(UUID userId, Cookie accessCookie) {
    }
}
