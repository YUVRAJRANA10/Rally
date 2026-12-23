package com.rally.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.Availability;
import com.rally.profile.domain.Skill;
import com.rally.profile.dto.CreateSkillRequest;
import com.rally.profile.dto.UpdateProfileRequest;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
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

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    private Skill javaSkill;
    private Skill reactSkill;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
        skillRepository.deleteAll();

        javaSkill = skillRepository.save(new Skill("java"));
        reactSkill = skillRepository.save(new Skill("react"));
    }

    @Test
    @DisplayName("Should expose skills publicly, protect /users/me/profile, update own profile, and expose public profile")
    void profileAndSkillsFlow() throws Exception {
        // 1. Public skills catalog + search
        mockMvc.perform(get("/api/v1/skills"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name", is("java")))
                .andExpect(jsonPath("$[1].name", is("react")));

        mockMvc.perform(get("/api/v1/skills").param("search", "reac"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name", is("react")));

        // 2. /users/me/profile must require authentication (must not match public /*/profile rule)
        mockMvc.perform(get("/api/v1/users/me/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        // 3. Register user to get access cookie
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("profile-user@example.com", "StrongPass123", "Initial Name"))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        Cookie accessCookie = registerResult.getResponse().getCookie("rally_access_token");
        UUID userId = UUID.fromString(json.get("user").get("id").asText());

        // 4. Update own profile with bio, links, LinkedIn, availability, weekdays, username, and skills
        UpdateProfileRequest updateRequest = new UpdateProfileRequest(
                "Yuvraj Builder",
                "Backend & full-stack engineer learning Spring Boot",
                "https://example.com/avatar.png",
                "https://github.com/YUVRAJRANA10",
                "https://rally.example.com",
                "https://www.linkedin.com/in/yuvraj-builder",
                Availability.FULL_TIME,
                java.util.List.of("MON", "WED", "FRI"),
                Set.of(javaSkill.getId(), reactSkill.getId()),
                "yuvraj-builder-08"
        );

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId", is(userId.toString())))
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.username", is("yuvraj-builder-08")))
                .andExpect(jsonPath("$.bio", is("Backend & full-stack engineer learning Spring Boot")))
                .andExpect(jsonPath("$.githubUrl", is("https://github.com/YUVRAJRANA10")))
                .andExpect(jsonPath("$.linkedinUrl", is("https://www.linkedin.com/in/yuvraj-builder")))
                .andExpect(jsonPath("$.availability", is("FULL_TIME")))
                .andExpect(jsonPath("$.availableDays[0]", is("MON")))
                .andExpect(jsonPath("$.availableDays[1]", is("WED")))
                .andExpect(jsonPath("$.availableDays[2]", is("FRI")))
                .andExpect(jsonPath("$.skills", hasSize(2)))
                .andExpect(jsonPath("$.skills[0].name", is("java")))
                .andExpect(jsonPath("$.skills[1].name", is("react")));

        // 5. Read own profile
        mockMvc.perform(get("/api/v1/users/me/profile")
                        .cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.username", is("yuvraj-builder-08")))
                .andExpect(jsonPath("$.skills", hasSize(2)));

        // 6. Read public profile without auth cookie (by ID and by @username)
        mockMvc.perform(get("/api/v1/users/{id}/profile", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.username", is("yuvraj-builder-08")))
                .andExpect(jsonPath("$.linkedinUrl", is("https://www.linkedin.com/in/yuvraj-builder")))
                .andExpect(jsonPath("$.availableDays", hasSize(3)))
                .andExpect(jsonPath("$.skills", hasSize(2)));

        mockMvc.perform(get("/api/v1/users/by-username/{username}/profile", "YUVRAJ-BUILDER-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId", is(userId.toString())))
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.username", is("yuvraj-builder-08")));
    }

    @Test
    @DisplayName("Should reject invalid URL schemes and unknown user/skill IDs")
    void profileValidationAndNotFound() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("val-profile@example.com", "StrongPass123", "Tester"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie accessCookie = registerResult.getResponse().getCookie("rally_access_token");

        UpdateProfileRequest badUrl = new UpdateProfileRequest(
                "Tester", null, null, "javascript:alert(1)", null, null, Set.of(), null);

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badUrl)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        UpdateProfileRequest badUsername = new UpdateProfileRequest(
                "Tester", null, null, null, null, null, Set.of(), "bad username!");

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badUsername)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        UpdateProfileRequest missingSkill = new UpdateProfileRequest(
                "Tester", null, null, null, null, null, Set.of(99999), null);

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingSkill)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("NOT_FOUND")));

        UpdateProfileRequest badLinkedinAndDay = new UpdateProfileRequest(
                "Tester",
                null,
                null,
                null,
                null,
                "ftp://linkedin.com/in/nope",
                Availability.WEEKENDS,
                java.util.List.of("FUNDAY"),
                Set.of(),
                null
        );

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badLinkedinAndDay)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        mockMvc.perform(get("/api/v1/users/{id}/profile", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("NOT_FOUND")));
    }

    @Test
    @DisplayName("Should search active builders by display name or exact email without exposing emails and require auth")
    void searchBuildersByDisplayNameAndExactEmail() throws Exception {
        mockMvc.perform(get("/api/v1/users/search").param("query", "alice"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        MvcResult searcherRes = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("searcher@example.com", "StrongPass123", "Searcher Dev"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie searcherCookie = searcherRes.getResponse().getCookie("rally_access_token");

        MvcResult aliceRes = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice.builder@example.com", "StrongPass123", "Alice Builder"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID aliceId = UUID.fromString(objectMapper.readTree(aliceRes.getResponse().getContentAsString())
                .get("user").get("id").asText());

        // Short queries under 2 chars return empty without error
        mockMvc.perform(get("/api/v1/users/search").param("query", "a").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Display name and @username search find Alice (case-insensitive) and exclude caller and email address
        mockMvc.perform(get("/api/v1/users/search").param("query", "alice").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].userId", is(aliceId.toString())))
                .andExpect(jsonPath("$[0].displayName", is("Alice Builder")))
                .andExpect(jsonPath("$[0].username", is("alice-builder")))
                .andExpect(jsonPath("$[0].email").doesNotExist());

        mockMvc.perform(get("/api/v1/users/search").param("query", "@alice-builder").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].userId", is(aliceId.toString())))
                .andExpect(jsonPath("$[0].username", is("alice-builder")));

        // Self-search does not return the current user
        mockMvc.perform(get("/api/v1/users/search").param("query", "Searcher").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Exact email lookup matches case-insensitively without returning email; partial email does not enumerate
        mockMvc.perform(get("/api/v1/users/search").param("query", "ALICE.BUILDER@example.com").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].userId", is(aliceId.toString())))
                .andExpect(jsonPath("$[0].email").doesNotExist());

        mockMvc.perform(get("/api/v1/users/search").param("query", "alice.builder@").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Inactive accounts are excluded
        var aliceUser = userRepository.findById(aliceId).orElseThrow();
        aliceUser.setActive(false);
        userRepository.saveAndFlush(aliceUser);

        mockMvc.perform(get("/api/v1/users/search").param("query", "alice").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Should assign distinct usernames for colliding display names and reject duplicate handle claims")
    void duplicateDisplayNameGetsUniqueUsernameAndConflictPreventsTakeover() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice1@example.com", "StrongPass123", "Alice Builder"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.username", is("alice-builder")));

        MvcResult secondAliceRes = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice2@example.com", "StrongPass123", "Alice Builder"))))
                .andExpect(status().isCreated())
                .andReturn();
        String secondAliceUsername = objectMapper.readTree(secondAliceRes.getResponse().getContentAsString())
                .get("user").get("username").asText();
        assertThat(secondAliceUsername).startsWith("alice-builder-");

        Cookie secondAliceCookie = secondAliceRes.getResponse().getCookie("rally_access_token");
        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(secondAliceCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest(
                                "Alice Two", null, null, null, null, null, Set.of(), "alice-builder"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("CONFLICT")));
    }

    @Test
    @DisplayName("Should create normalized custom skills when authenticated, deduplicate repeats, and reject invalid inputs")
    void createCustomSkillNormalizesDeduplicatesAndRequiresAuth() throws Exception {
        // Anonymous callers cannot create custom skills
        mockMvc.perform(post("/api/v1/skills")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSkillRequest("Tailwind CSS"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("skills-dev@example.com", "StrongPass123", "Skills Dev"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookie = regRes.getResponse().getCookie("rally_access_token");

        // Creating a fresh skill normalizes whitespace and casing
        MvcResult firstCreate = mockMvc.perform(post("/api/v1/skills")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSkillRequest("  Tailwind   CSS "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name", is("tailwind-css")))
                .andReturn();

        int skillId = objectMapper.readTree(firstCreate.getResponse().getContentAsString()).get("id").asInt();

        // Submitting an equivalent form returns existing skill with 200 OK instead of failing
        mockMvc.perform(post("/api/v1/skills")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSkillRequest("tailwind-css"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(skillId)))
                .andExpect(jsonPath("$.name", is("tailwind-css")));

        // Special characters like c++ or next.js succeed
        mockMvc.perform(post("/api/v1/skills")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSkillRequest("Next.js"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name", is("next.js")));

        // Malformed symbols are rejected cleanly with 400
        mockMvc.perform(post("/api/v1/skills")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateSkillRequest("---invalid!"))))
                .andExpect(status().isBadRequest());

        // Custom skill appears in GET /api/v1/skills?search=tailwind and attaches cleanly to profile
        mockMvc.perform(get("/api/v1/skills").param("search", "tailwind"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id", is(skillId)))
                .andExpect(jsonPath("$[0].name", is("tailwind-css")));

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest(
                                "Skills Dev", null, null, null, null, null, Set.of(skillId), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills[0].name", is("tailwind-css")));
    }

    @Test
    @DisplayName("Should expose OpenAPI specification publicly")
    void openApiDocsAccessible() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rally API")));
    }
}
