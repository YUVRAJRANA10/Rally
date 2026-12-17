package com.rally.recruitment;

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
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SendInvitationRequest;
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
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InvitationAndMembershipIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private MessageRepository messageRepository;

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
    @DisplayName("Should support invite to private rally, decline/reinvite/accept, leave/remove without D5 auto-reopen, and rejoin")
    void invitationAndMembershipDepartureLifecycle() throws Exception {
        AuthPair owner = registerUser("inv-owner@example.com", "Owner");
        AuthPair invitee = registerUser("inv-user@example.com", "Invitee");
        AuthPair outsider = registerUser("inv-outsider@example.com", "Outsider");

        CreateRallyRequest privateRallyReq = new CreateRallyRequest(
                "Stealth Founders",
                "Private invite-only founder team.",
                RallyCategory.STARTUP,
                2,
                null,
                null,
                false,
                List.of(new OpenRoleRequest("CTO", "Architecture", 1, Set.of()))
        );

        MvcResult rallyRes = mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(privateRallyReq)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode rallyJson = objectMapper.readTree(rallyRes.getResponse().getContentAsString());
        String rallyId = rallyJson.get("id").asText();
        UUID roleId = UUID.fromString(rallyJson.get("openRoles").get(0).get("id").asText());

        // Non-member cannot invite -> 403
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(outsider.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(invitee.userId(), roleId, "Hi", null))))
                .andExpect(status().isForbidden());

        // Owner invites user to private rally -> 201
        String firstInviteId = sendInvite(owner.accessCookie(), rallyId, invitee.userId(), roleId, "Come build with us");

        // Duplicate pending invitation -> 409
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(invitee.userId(), roleId, "Dup", null))))
                .andExpect(status().isConflict());

        // Invitee views /users/me/invitations -> sees 1 pending
        mockMvc.perform(get("/api/v1/users/me/invitations")
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].rallyTitle", is("Stealth Founders")))
                .andExpect(jsonPath("$[0].openRoleTitle", is("CTO")));

        // Outsider cannot accept/decline invitee's invitation -> 403
        mockMvc.perform(patch("/api/v1/invitations/" + firstInviteId + "/accept")
                        .with(csrf())
                        .cookie(outsider.accessCookie()))
                .andExpect(status().isForbidden());

        // Invitee declines -> 200 DECLINED
        mockMvc.perform(patch("/api/v1/invitations/" + firstInviteId + "/decline")
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("DECLINED")));

        // Owner re-invites after decline -> 201 (history has 2 invites)
        String secondInviteId = sendInvite(owner.accessCookie(), rallyId, invitee.userId(), roleId, "Re-inviting you");
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/invitations")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Invitee accepts -> 200 ACCEPTED, fills capacity 2/2 and closes recruitment
        mockMvc.perform(patch("/api/v1/invitations/" + secondInviteId + "/accept")
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        // Members list accessible to member (2), forbidden to outsider (403)
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/members")
                        .cookie(outsider.accessCookie()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/members")
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Owner cannot leave own rally -> 409
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/leave")
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isConflict());

        // Member leaves -> 204; count -> 1, role slot released, recruitment stays CLOSED per D5!
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/leave")
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/rallies/" + rallyId)
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentMemberCount", is(1)))
                .andExpect(jsonPath("$.recruitmentStatus", is("CLOSED")))
                .andExpect(jsonPath("$.openRoles[0].slotsFilled", is(0)))
                .andExpect(jsonPath("$.openRoles[0].slotsAvailable", is(1)));

        // Owner manually reopens recruitment -> 200 OPEN (D5)
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/recruitment")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitmentStatus", is("OPEN")));

        // Former member can rejoin via normal invitation flow (D4)
        String thirdInviteId = sendInvite(owner.accessCookie(), rallyId, invitee.userId(), roleId, "Welcome back");
        mockMvc.perform(patch("/api/v1/invitations/" + thirdInviteId + "/accept")
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        // Non-owner cannot remove member -> 403
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/members/" + owner.userId())
                        .with(csrf())
                        .cookie(invitee.accessCookie()))
                .andExpect(status().isForbidden());

        // Owner cannot remove self -> 409
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/members/" + owner.userId())
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isConflict());

        // Owner removes member -> 204; count -> 1, role slot released, recruitment remains CLOSED per D5
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/members/" + invitee.userId())
                        .with(csrf())
                        .cookie(owner.accessCookie()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/rallies/" + rallyId)
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentMemberCount", is(1)))
                .andExpect(jsonPath("$.recruitmentStatus", is("CLOSED")))
                .andExpect(jsonPath("$.openRoles[0].slotsFilled", is(0)));
    }

    private String sendInvite(Cookie ownerCookie, String rallyId, UUID inviteeId, UUID roleId, String msg)
            throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(inviteeId, roleId, msg, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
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
