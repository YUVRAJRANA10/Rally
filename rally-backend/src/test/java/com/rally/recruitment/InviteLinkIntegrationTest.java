package com.rally.recruitment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.recruitment.repository.RallyInviteLinkRepository;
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

import static org.hamcrest.Matchers.hasItem;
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
class InviteLinkIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RallyInviteLinkRepository inviteLinkRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private ActivityRepository activityRepository;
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
        inviteLinkRepository.deleteAll();
        notificationRepository.deleteAll();
        activityRepository.deleteAll();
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
    @DisplayName("Owner generates, rotates, and revokes shareable invite link for private rally and approves applicants")
    void shareableInviteLinkLifecycleWithApproval() throws Exception {
        UserSession owner = register("link-owner@example.com", "Link Owner");
        UserSession joiner = register("link-joiner@example.com", "Link Joiner");

        // Create a PRIVATE rally with an open role
        CreateRallyRequest createReq = new CreateRallyRequest(
                "Secret Lab Squad",
                "Private invite-link team collaboration.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                false,
                List.of(new OpenRoleRequest("Designer", "UI/UX design", 1, Set.of()))
        );

        JsonNode rallyJson = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(owner.cookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        String rallyId = rallyJson.get("id").asText();
        String roleId = rallyJson.get("openRoles").get(0).get("id").asText();

        // Direct detail and direct apply remain blocked for non-member on a private rally
        mockMvc.perform(get("/api/v1/rallies/" + rallyId)
                        .cookie(joiner.cookie()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(joiner.cookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitApplicationRequest(null, "Direct apply"))))
                .andExpect(status().isForbidden());

        // Non-owner cannot generate invite link
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invite-link")
                        .with(csrf())
                        .cookie(joiner.cookie()))
                .andExpect(status().isForbidden());

        // Owner generates initial link
        String token1 = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invite-link")
                        .with(csrf())
                        .cookie(owner.cookie()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active", is(true)))
                .andReturn().getResponse().getContentAsString()).get("token").asText();

        // Rotating replaces token1 so token1 immediately stops working
        String token2 = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invite-link")
                        .with(csrf())
                        .cookie(owner.cookie()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/v1/invite-links/" + token1))
                .andExpect(status().isNotFound());

        // Unauthenticated visitor can preview safe rally metadata via token2
        mockMvc.perform(get("/api/v1/invite-links/" + token2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("Secret Lab Squad")))
                .andExpect(jsonPath("$.isPublic", is(false)))
                .andExpect(jsonPath("$.canApply", is(true)));

        // Joiner submits owner-approved join request via invite link -> creates PENDING application + owner notification
        String applicationId = objectMapper.readTree(mockMvc.perform(post("/api/v1/invite-links/" + token2 + "/apply")
                        .with(csrf())
                        .cookie(joiner.cookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitApplicationRequest(UUID.fromString(roleId), "Found link on Discord!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.openRoleTitle", is("Designer")))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Owner sees APPLICATION_RECEIVED notification
        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].type", hasItem("APPLICATION_RECEIVED")));

        // Before approval, joiner STILL cannot access private workspace
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/workspace")
                        .cookie(joiner.cookie()))
                .andExpect(status().isForbidden());

        // Owner accepts application -> joiner enters workspace as MEMBER
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/applications/" + applicationId + "/accept")
                        .with(csrf())
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/workspace")
                        .cookie(joiner.cookie()))
                .andExpect(status().isOk());

        // Owner revokes invite link -> 404 for visitors afterward
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/invite-link")
                        .with(csrf())
                        .cookie(owner.cookie()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/invite-links/" + token2))
                .andExpect(status().isNotFound());
    }

    private UserSession register(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, "SecurePass123!", displayName))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return new UserSession(
                UUID.fromString(json.get("user").get("id").asText()),
                res.getResponse().getCookie("rally_access_token")
        );
    }

    private record UserSession(UUID userId, Cookie cookie) {
    }
}
