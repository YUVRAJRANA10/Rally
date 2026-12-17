package com.rally.rally;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.chat.repository.MessageRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.domain.Skill;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.UpdateRallyRequest;
import com.rally.rally.dto.UpdateRallyStatusRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.workspace.repository.ActivityRepository;
import jakarta.servlet.http.Cookie;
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
import static org.hamcrest.Matchers.notNullValue;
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
class RallyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RallyRepository rallyRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SkillRepository skillRepository;

    private Skill javaSkill;
    private Skill reactSkill;
    private Skill mlSkill;

    @BeforeEach
    void setUp() {
        messageRepository.deleteAll();
        activityRepository.deleteAll();
        notificationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
        skillRepository.deleteAll();

        javaSkill = skillRepository.save(new Skill("java"));
        reactSkill = skillRepository.save(new Skill("react"));
        mlSkill = skillRepository.save(new Skill("machine-learning"));
    }

    @Test
    @DisplayName("Should create rally with owner membership, enforce public vs member views, and block non-owner edits")
    void rallyLifecycleAndAuthorization() throws Exception {
        Cookie ownerCookie = registerAndGetCookie("owner@example.com", "Owner User");
        Cookie otherCookie = registerAndGetCookie("other@example.com", "Other User");

        // Unauthenticated create -> 401
        CreateRallyRequest createReq = new CreateRallyRequest(
                "Rally Core Team",
                "Building a real-time team collaboration workspace using Spring Boot.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                true,
                List.of(new OpenRoleRequest("Frontend Dev", "React UI", 1, Set.of(reactSkill.getId())))
        );

        mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isUnauthorized());

        // Owner creates rally -> 201 + owner membership created
        MvcResult createResult = mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.title", is("Rally Core Team")))
                .andExpect(jsonPath("$.status", is("ACTIVE")))
                .andExpect(jsonPath("$.recruitmentStatus", is("OPEN")))
                .andExpect(jsonPath("$.currentMemberCount", is(1)))
                .andExpect(jsonPath("$.isMember", is(true)))
                .andExpect(jsonPath("$.currentUserRole", is("OWNER")))
                .andExpect(jsonPath("$.members", hasSize(1)))
                .andExpect(jsonPath("$.members[0].role", is("OWNER")))
                .andExpect(jsonPath("$.openRoles[0].requiredSkills[0].name", is("react")))
                .andReturn();

        UUID rallyId = UUID.fromString(
                objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText());

        // Anonymous visitor sees public view (no members array)
        mockMvc.perform(get("/api/v1/rallies/{id}", rallyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("Rally Core Team")))
                .andExpect(jsonPath("$.isMember", is(false)))
                .andExpect(jsonPath("$.members").doesNotExist());

        // Authenticated non-member sees public view (no members array)
        mockMvc.perform(get("/api/v1/rallies/{id}", rallyId)
                        .cookie(otherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isMember", is(false)))
                .andExpect(jsonPath("$.members").doesNotExist());

        // Non-owner cannot update rally, status, or recruitment -> 403
        UpdateRallyRequest updateReq = new UpdateRallyRequest(
                "Hijacked Title",
                "Trying to overwrite someone else's rally.",
                RallyCategory.HACKATHON,
                5,
                null,
                null,
                true,
                List.of()
        );

        mockMvc.perform(put("/api/v1/rallies/{id}", rallyId)
                        .with(csrf())
                        .cookie(otherCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/rallies/{id}/status", rallyId)
                        .with(csrf())
                        .cookie(otherCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.CANCELLED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/rallies/{id}/recruitment", rallyId)
                        .with(csrf())
                        .cookie(otherCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRecruitmentStatusRequest(RecruitmentStatus.CLOSED))))
                .andExpect(status().isForbidden());

        // Owner closes and reopens recruitment independently of project lifecycle
        mockMvc.perform(patch("/api/v1/rallies/{id}/recruitment", rallyId)
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRecruitmentStatusRequest(RecruitmentStatus.CLOSED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACTIVE")))
                .andExpect(jsonPath("$.recruitmentStatus", is("CLOSED")));

        mockMvc.perform(patch("/api/v1/rallies/{id}/recruitment", rallyId)
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recruitmentStatus", is("OPEN")));

        // Owner transitions ACTIVE -> COMPLETED (closes recruitment) -> ARCHIVED
        mockMvc.perform(patch("/api/v1/rallies/{id}/status", rallyId)
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.COMPLETED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")))
                .andExpect(jsonPath("$.recruitmentStatus", is("CLOSED")));

        mockMvc.perform(patch("/api/v1/rallies/{id}/status", rallyId)
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.ARCHIVED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ARCHIVED")));

        // Invalid transition ARCHIVED -> ACTIVE -> 409
        mockMvc.perform(patch("/api/v1/rallies/{id}/status", rallyId)
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyStatusRequest(RallyStatus.ACTIVE))))
                .andExpect(status().isConflict());

        // Owner's /users/me/rallies lists their rally
        mockMvc.perform(get("/api/v1/users/me/rallies")
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(rallyId.toString())));
    }

    @Test
    @DisplayName("Should discover rallies with category, keyword, skill filters, pagination, and hide private rallies")
    void discoveryFilteringAndPagination() throws Exception {
        Cookie ownerCookie = registerAndGetCookie("disc-owner@example.com", "Discovery Owner");
        Cookie outsiderCookie = registerAndGetCookie("disc-other@example.com", "Outsider");

        createSampleRally(ownerCookie, "AI Campus Navigator", "Machine learning campus pathfinder.",
                RallyCategory.HACKATHON, true, List.of(new OpenRoleRequest("ML Eng", null, 1, Set.of(mlSkill.getId()))));

        createSampleRally(ownerCookie, "Spring Boot API Kit", "Production Java backend starter.",
                RallyCategory.OPEN_SOURCE, true, List.of(new OpenRoleRequest("Java Eng", null, 2, Set.of(javaSkill.getId()))));

        UUID privateId = createSampleRally(ownerCookie, "Stealth Startup", "Private project not in public discovery.",
                RallyCategory.STARTUP, false, List.of());

        // Default discovery hides private rally -> 2 public rallies
        mockMvc.perform(get("/api/v1/rallies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.content", hasSize(2)));

        // Category filter
        mockMvc.perform(get("/api/v1/rallies").param("category", "HACKATHON"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("AI Campus Navigator")));

        // Keyword search
        mockMvc.perform(get("/api/v1/rallies").param("search", "spring boot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("Spring Boot API Kit")));

        // Skill filter
        mockMvc.perform(get("/api/v1/rallies").param("skillIds", mlSkill.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].title", is("AI Campus Navigator")));

        // Pagination
        mockMvc.perform(get("/api/v1/rallies").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.last", is(false)));

        // Private rally access checks: 401 anonymous, 403 non-member, 200 member
        mockMvc.perform(get("/api/v1/rallies/{id}", privateId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/rallies/{id}", privateId)
                        .cookie(outsiderCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/rallies/{id}", privateId)
                        .cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title", is("Stealth Startup")));
    }

    private Cookie registerAndGetCookie(String email, String displayName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(email, "StrongPass123", displayName))))
                .andExpect(status().isCreated())
                .andReturn();
        return result.getResponse().getCookie("rally_access_token");
    }

    private UUID createSampleRally(
            Cookie ownerCookie,
            String title,
            String description,
            RallyCategory category,
            boolean isPublic,
            List<OpenRoleRequest> roles) throws Exception {
        CreateRallyRequest req = new CreateRallyRequest(
                title, description, category, 4, null, null, isPublic, roles);
        MvcResult res = mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }
}
