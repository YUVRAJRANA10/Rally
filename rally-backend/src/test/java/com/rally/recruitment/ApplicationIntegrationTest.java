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
import com.rally.rally.dto.UpdateRallyRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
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
class ApplicationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
        applicationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
        skillRepository.deleteAll();
    }

    @Test
    @DisplayName("Should support submit, list, view, reject, withdraw, reapply with history, and accept closing capacity")
    void applicationLifecycleAndReapplicationHistory() throws Exception {
        Cookie ownerCookie = registerAndGetCookie("owner@example.com", "Owner User");
        Cookie applicantCookie = registerAndGetCookie("applicant@example.com", "Applicant One");
        Cookie secondApplicantCookie = registerAndGetCookie("applicant2@example.com", "Applicant Two");
        Cookie outsiderCookie = registerAndGetCookie("outsider@example.com", "Outsider");

        CreateRallyRequest createReq = new CreateRallyRequest(
                "AI Study Group",
                "Collaborating on applied LLM tooling and evaluations.",
                RallyCategory.STARTUP,
                2,
                null,
                null,
                true,
                List.of(new OpenRoleRequest("ML Engineer", "Model evals", 1, Set.of()))
        );

        MvcResult createResult = mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode rallyJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String rallyId = rallyJson.get("id").asText();
        String roleId = rallyJson.get("openRoles").get(0).get("id").asText();

        // Unauthenticated submit -> 401
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // Owner applying to own rally -> 409
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // Submit application -> 201
        SubmitApplicationRequest applyReq = new SubmitApplicationRequest(
                java.util.UUID.fromString(roleId), "Excited to contribute on evaluations!");

        MvcResult firstApply = mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(applyReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.openRoleTitle", is("ML Engineer")))
                .andExpect(jsonPath("$.applicantDisplayName", is("Applicant One")))
                .andReturn();

        String firstAppId = objectMapper.readTree(firstApply.getResponse().getContentAsString()).get("id").asText();

        // Duplicate pending application -> 409
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(applyReq)))
                .andExpect(status().isConflict());

        // Non-owner listing rally applications -> 403
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/applications")
                        .cookie(applicantCookie))
                .andExpect(status().isForbidden());

        // Outsider viewing single application -> 403
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/applications/" + firstAppId)
                        .cookie(outsiderCookie))
                .andExpect(status().isForbidden());

        // Applicant and owner can view single application -> 200
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/applications/" + firstAppId)
                        .cookie(applicantCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(firstAppId)));

        // Non-owner cannot reject -> 403
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/applications/" + firstAppId + "/reject")
                        .with(csrf())
                        .cookie(outsiderCookie))
                .andExpect(status().isForbidden());

        // Owner rejects first application -> 200 REJECTED
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/applications/" + firstAppId + "/reject")
                        .with(csrf())
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")))
                .andExpect(jsonPath("$.reviewedBy").isNotEmpty());

        // Applicant reapplies after rejection -> 201 (new row)
        MvcResult secondApply = mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitApplicationRequest(java.util.UUID.fromString(roleId), "Second try"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andReturn();

        String secondAppId = objectMapper.readTree(secondApply.getResponse().getContentAsString()).get("id").asText();

        // Outsider cannot withdraw applicant's application -> 403
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/applications/" + secondAppId)
                        .with(csrf())
                        .cookie(outsiderCookie))
                .andExpect(status().isForbidden());

        // Applicant withdraws second application -> 204
        mockMvc.perform(delete("/api/v1/rallies/" + rallyId + "/applications/" + secondAppId)
                        .with(csrf())
                        .cookie(applicantCookie))
                .andExpect(status().isNoContent());

        // Applicant reapplies after withdrawal -> 201 (history has 3 entries)
        MvcResult thirdApply = mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitApplicationRequest(java.util.UUID.fromString(roleId), "Third try"))))
                .andExpect(status().isCreated())
                .andReturn();

        String thirdAppId = objectMapper.readTree(thirdApply.getResponse().getContentAsString()).get("id").asText();

        // /users/me/applications returns all 3 historical rows for applicant
        mockMvc.perform(get("/api/v1/users/me/applications")
                        .cookie(applicantCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        // Owner filters ?status=PENDING -> only 1 pending
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/applications")
                        .param("status", "PENDING")
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(thirdAppId)));

        // Owner accepts third application -> 200 ACCEPTED, closes recruitment at capacity 2/2
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/applications/" + thirdAppId + "/accept")
                        .with(csrf())
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        // Verify rally updated: 2/2 members, CLOSED recruitment, role filled
        mockMvc.perform(get("/api/v1/rallies/" + rallyId)
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentMemberCount", is(2)))
                .andExpect(jsonPath("$.recruitmentStatus", is("CLOSED")))
                .andExpect(jsonPath("$.openRoles[0].slotsFilled", is(1)))
                .andExpect(jsonPath("$.openRoles[0].slotsAvailable", is(0)));

        // Another user cannot apply once recruitment is closed -> 409
        mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/applications")
                        .with(csrf())
                        .cookie(secondApplicantCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Should block non-member applications to private rallies without exposing metadata, while preserving review/withdraw on prior applications")
    void privateRallyInviteOnlyAndExistingApplicationContinuity() throws Exception {
        Cookie ownerCookie = registerAndGetCookie("priv-owner@example.com", "Private Owner");
        Cookie applicantOneCookie = registerAndGetCookie("priv-app1@example.com", "Applicant One");
        Cookie applicantTwoCookie = registerAndGetCookie("priv-app2@example.com", "Applicant Two");
        Cookie applicantThreeCookie = registerAndGetCookie("priv-app3@example.com", "Applicant Three");

        // 1. Private rally created directly with isPublic = false -> invite-only
        CreateRallyRequest privateReq = new CreateRallyRequest(
                "Secret Stealth Startup",
                "Confidential prototype details.",
                RallyCategory.STARTUP,
                2,
                null,
                null,
                false,
                List.of(new OpenRoleRequest("Stealth Engineer", "Core backend", 1, Set.of()))
        );
        MvcResult privateRes = mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(privateReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String privateRallyId = objectMapper.readTree(privateRes.getResponse().getContentAsString()).get("id").asText();

        // Close recruitment on private rally too; outsider must still get 403 (not 409 "Recruitment is closed")
        mockMvc.perform(patch("/api/v1/rallies/" + privateRallyId + "/recruitment")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recruitmentStatus\":\"CLOSED\"}"))
                .andExpect(status().isOk());

        // Non-member applying to private rally (even with arbitrary openRoleId) gets 403 with zero leaked title/roles/capacity
        MvcResult forbiddenRes = mockMvc.perform(post("/api/v1/rallies/" + privateRallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantOneCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitApplicationRequest(java.util.UUID.randomUUID(), "Please accept me"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.error", is("FORBIDDEN")))
                .andExpect(jsonPath("$.message", is("Private rallies are invite-only and do not accept applications")))
                .andReturn();

        String forbiddenBody = forbiddenRes.getResponse().getContentAsString();
        assertThat(forbiddenBody).doesNotContain("Secret Stealth Startup", "Stealth Engineer", "capacity", "maxMembers");

        // 2. Public rally receives pending applications, then owner toggles isPublic -> false
        CreateRallyRequest publicReq = new CreateRallyRequest(
                "Open Turned Stealth",
                "Started public then moved private.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                true,
                List.of()
        );
        MvcResult publicRes = mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(publicReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String transitionedRallyId = objectMapper.readTree(publicRes.getResponse().getContentAsString()).get("id").asText();

        String app1Id = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + transitionedRallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantOneCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        String app2Id = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + transitionedRallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantTwoCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        UpdateRallyRequest makePrivateReq = new UpdateRallyRequest(
                "Open Turned Stealth",
                "Started public then moved private.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                false,
                List.of()
        );
        mockMvc.perform(put("/api/v1/rallies/" + transitionedRallyId)
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(makePrivateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPublic", is(false)));

        // New non-member submission after becoming private -> 403
        mockMvc.perform(post("/api/v1/rallies/" + transitionedRallyId + "/applications")
                        .with(csrf())
                        .cookie(applicantThreeCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // Existing applications remain reviewable and withdrawable
        mockMvc.perform(patch("/api/v1/rallies/" + transitionedRallyId + "/applications/" + app1Id + "/accept")
                        .with(csrf())
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        mockMvc.perform(delete("/api/v1/rallies/" + transitionedRallyId + "/applications/" + app2Id)
                        .with(csrf())
                        .cookie(applicantTwoCookie))
                .andExpect(status().isNoContent());
    }

    private Cookie registerAndGetCookie(String email, String displayName) throws Exception {
        RegisterRequest req = new RegisterRequest(email, "SecurePass123!", displayName);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return result.getResponse().getCookie("rally_access_token");
    }
}
