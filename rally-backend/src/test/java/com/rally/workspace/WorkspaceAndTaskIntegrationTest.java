package com.rally.workspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.chat.repository.MessageRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.task.domain.TaskPriority;
import com.rally.task.domain.TaskStatus;
import com.rally.task.dto.CreateTaskRequest;
import com.rally.task.dto.UpdateTaskRequest;
import com.rally.task.dto.UpdateTaskStatusRequest;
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

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkspaceAndTaskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SkillRepository skillRepository;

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
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
        skillRepository.deleteAll();
    }

    @Test
    @DisplayName("Should enforce member-only access, manage tasks & resources, notify assignees, and record activity events")
    void workspaceTasksResourcesAndActivityLifecycle() throws Exception {
        AuthPair owner = registerUser("ws-owner@example.com", "Owner");
        AuthPair member = registerUser("ws-member@example.com", "Member");
        AuthPair outsider = registerUser("ws-outsider@example.com", "Outsider");

        CreateRallyRequest rallyReq = new CreateRallyRequest(
                "Workspace Squad",
                "Collaborating on tasks and shared links.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                true,
                List.of()
        );
        String rallyId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rallyReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Invite and accept member -> MEMBER_JOINED activity event
        String inviteId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(member.userId(), null, "Join workspace", null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/v1/invitations/" + inviteId + "/accept")
                        .with(csrf())
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk());

        // Non-member gets 403 across all workspace & task endpoints
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/workspace")
                        .cookie(outsider.accessCookie()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/activity")
                        .cookie(outsider.accessCookie()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(outsider.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateResourceRequest("Docs", "https://example.com", null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/tasks")
                        .with(csrf())
                        .cookie(outsider.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTaskRequest("Hack", null, TaskPriority.LOW, null, null))))
                .andExpect(status().isForbidden());

        // Cannot assign task to non-member -> 400
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/tasks")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTaskRequest("Bad Assignee", null, TaskPriority.MEDIUM, outsider.userId(), null))))
                .andExpect(status().isBadRequest());

        // Owner creates task assigned to member -> 201 + TASK_ASSIGNED notification + TASK_CREATED activity
        String taskId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/tasks")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTaskRequest("Set up CI", "GitHub Actions pipeline", TaskPriority.HIGH, member.userId(), null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("TODO")))
                .andExpect(jsonPath("$.priority", is("HIGH")))
                .andExpect(jsonPath("$.assigneeDisplayName", is("Member")))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].type", hasItem("TASK_ASSIGNED")));

        // Task status transitions TODO -> IN_PROGRESS -> DONE (DONE creates TASK_COMPLETED activity)
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/tasks/" + taskId + "/status")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateTaskStatusRequest(TaskStatus.IN_PROGRESS))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("IN_PROGRESS")));

        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/tasks/" + taskId + "/status")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateTaskStatusRequest(TaskStatus.DONE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("DONE")));

        // Filter tasks by ?status=DONE and ?assigneeId=...
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/tasks")
                        .param("status", "DONE")
                        .param("assigneeId", member.userId().toString())
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Non-creator member cannot delete owner's task -> 403
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/tasks/" + taskId)
                        .with(csrf())
                        .cookie(member.accessCookie()))
                .andExpect(status().isForbidden());

        // Update task works cleanly
        mockMvc.perform(put("/api/v1/rallies/" + rallyId + "/tasks/" + taskId)
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateTaskRequest("Set up CI/CD", "Updated desc", TaskPriority.MEDIUM, member.userId(), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("Set up CI/CD")));

        // Resource rejects invalid URL scheme -> 400
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateResourceRequest("Bad URL", "javascript:alert(1)", null))))
                .andExpect(status().isBadRequest());

        // Member adds valid resource -> 201 + RESOURCE_ADDED activity
        String resourceId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateResourceRequest("Architecture Doc", "https://github.com/org/repo", "Main spec"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addedByDisplayName", is("Member")))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Workspace overview aggregates rally, members, task counts, resources, and activity
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/workspace")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members", hasSize(2)))
                .andExpect(jsonPath("$.taskCounts.done", is(1)))
                .andExpect(jsonPath("$.resources", hasSize(1)))
                .andExpect(jsonPath("$.recentActivity", hasSize(4)));

        // Activity log includes MEMBER_JOINED, TASK_CREATED, TASK_COMPLETED, RESOURCE_ADDED
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/activity")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].eventType", hasItem("MEMBER_JOINED")))
                .andExpect(jsonPath("$.content[*].eventType", hasItem("TASK_CREATED")))
                .andExpect(jsonPath("$.content[*].eventType", hasItem("TASK_COMPLETED")))
                .andExpect(jsonPath("$.content[*].eventType", hasItem("RESOURCE_ADDED")));

        // Private uploaded workspace file masks external URL and requires active membership to download
        CreateResourceRequest privateFileReq = new CreateResourceRequest(
                "Confidential Design PDF",
                null,
                "Uploaded via workspace",
                "rally/resources/" + rallyId + "/spec.pdf",
                "raw",
                "pdf",
                "spec.pdf",
                2048L
        );
        MvcResult fileRes = mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(privateFileReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isFile", is(true)))
                .andExpect(jsonPath("$.url").doesNotExist())
                .andExpect(jsonPath("$.fileName", is("spec.pdf")))
                .andReturn();
        JsonNode fileJson = objectMapper.readTree(fileRes.getResponse().getContentAsString());
        String fileResourceId = fileJson.get("id").asText();
        org.assertj.core.api.Assertions.assertThat(fileJson.get("downloadPath").asText())
                .isEqualTo("/api/v1/rallies/" + rallyId + "/resources/" + fileResourceId + "/download");

        // Cross-rally publicId spoofing is rejected with 400
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/resources")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateResourceRequest(
                                "Spoofed File", null, null,
                                "rally/resources/" + UUID.randomUUID() + "/leak.pdf",
                                "raw", "pdf", "leak.pdf", 100L))))
                .andExpect(status().isBadRequest());

        // Outsider cannot hit resource download proxy -> 403
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/resources/" + fileResourceId + "/download")
                        .cookie(outsider.accessCookie()))
                .andExpect(status().isForbidden());

        // Creator deletes resource and owner deletes task -> 204
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/resources/" + resourceId)
                        .with(csrf())
                        .cookie(member.accessCookie()))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/tasks/" + taskId)
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isNoContent());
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
