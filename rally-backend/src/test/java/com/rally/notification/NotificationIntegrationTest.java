package com.rally.notification;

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
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.InvitationRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private MessageRepository messageRepository;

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
    @DisplayName("Should persist recruitment and departure notifications, enforce ownership, and support read-state endpoints")
    void notificationLifecycleAndReadState() throws Exception {
        AuthPair owner = registerUser("notif-owner@example.com", "Owner");
        AuthPair applicant = registerUser("notif-app@example.com", "Applicant");
        AuthPair invitee = registerUser("notif-inv@example.com", "Invitee");

        CreateRallyRequest req = new CreateRallyRequest(
                "Notification Squad",
                "Testing persisted recruitment notifications.",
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
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // 1. Submit application -> owner receives APPLICATION_RECEIVED
        String appId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicant.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitApplicationRequest(null, "Let me join"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // 2. Owner rejects application -> applicant receives APPLICATION_REJECTED
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/applications/" + appId + "/reject")
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk());

        // 3. Owner invites invitee -> invitee receives INVITATION_RECEIVED; invitee accepts -> owner receives INVITATION_ACCEPTED
        String inviteId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(invitee.userId(), null, "Join us", null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/v1/invitations/" + inviteId + "/accept")
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isOk());

        // 4. Invitee leaves -> owner receives MEMBER_LEFT (total 3 notifications for owner)
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/leave")
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount", is(3)));

        MvcResult ownerListRes = mockMvc.perform(get("/api/v1/notifications")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andReturn();

        String firstOwnerNotifId = objectMapper.readTree(ownerListRes.getResponse().getContentAsString())
                .get("content").get(0).get("id").asText();

        // Another user cannot mark owner's notification read -> 403
        mockMvc.perform(patch("/api/v1/notifications/" + firstOwnerNotifId + "/read")
                        .with(csrf())
                        .cookie(applicant.accessCookie()))
                .andExpect(status().isForbidden());

        // Owner marks 1 read -> unread count drops to 2; ?unread=true returns 2; unread-first ordering verified
        mockMvc.perform(patch("/api/v1/notifications/" + firstOwnerNotifId + "/read")
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRead", is(true)));

        mockMvc.perform(get("/api/v1/notifications")
                        .param("unread", "true")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));

        // Unread-first ordering puts read item last on default GET
        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].isRead", is(false)))
                .andExpect(jsonPath("$.content[2].isRead", is(true)));

        // Mark all read -> unreadCount becomes 0
        mockMvc.perform(post("/api/v1/notifications/read-all")
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedRead", is(2)));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount", is(0)));

        // Applicant received APPLICATION_REJECTED
        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(applicant.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type", is("APPLICATION_REJECTED")));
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
