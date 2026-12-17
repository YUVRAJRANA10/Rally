package com.rally.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.Availability;
import com.rally.profile.domain.Skill;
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

        // 4. Update own profile with bio, links, availability, and skills
        UpdateProfileRequest updateRequest = new UpdateProfileRequest(
                "Yuvraj Builder",
                "Backend & full-stack engineer learning Spring Boot",
                "https://example.com/avatar.png",
                "https://github.com/YUVRAJRANA10",
                "https://rally.example.com",
                Availability.FULL_TIME,
                Set.of(javaSkill.getId(), reactSkill.getId())
        );

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId", is(userId.toString())))
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.bio", is("Backend & full-stack engineer learning Spring Boot")))
                .andExpect(jsonPath("$.githubUrl", is("https://github.com/YUVRAJRANA10")))
                .andExpect(jsonPath("$.availability", is("FULL_TIME")))
                .andExpect(jsonPath("$.skills", hasSize(2)))
                .andExpect(jsonPath("$.skills[0].name", is("java")))
                .andExpect(jsonPath("$.skills[1].name", is("react")));

        // 5. Read own profile
        mockMvc.perform(get("/api/v1/users/me/profile")
                        .cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.skills", hasSize(2)));

        // 6. Read public profile without auth cookie
        mockMvc.perform(get("/api/v1/users/{id}/profile", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName", is("Yuvraj Builder")))
                .andExpect(jsonPath("$.skills", hasSize(2)));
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
                "Tester", null, null, "javascript:alert(1)", null, null, Set.of());

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badUrl)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        UpdateProfileRequest missingSkill = new UpdateProfileRequest(
                "Tester", null, null, null, null, null, Set.of(99999));

        mockMvc.perform(put("/api/v1/users/me/profile")
                        .with(csrf())
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingSkill)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("NOT_FOUND")));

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

        // Display name search finds Alice (case-insensitive) and excludes caller and email address
        mockMvc.perform(get("/api/v1/users/search").param("query", "alice").cookie(searcherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].userId", is(aliceId.toString())))
                .andExpect(jsonPath("$[0].displayName", is("Alice Builder")))
                .andExpect(jsonPath("$[0].email").doesNotExist());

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
    @DisplayName("Should expose OpenAPI specification publicly")
    void openApiDocsAccessible() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rally API")));
    }
}
