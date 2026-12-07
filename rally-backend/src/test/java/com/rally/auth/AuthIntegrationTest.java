package com.rally.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.domain.RefreshToken;
import com.rally.auth.domain.User;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.LogoutRequest;
import com.rally.auth.dto.RefreshRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.repository.ProfileRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void cleanDatabase() {
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should register user and initial profile atomically, login, refresh, and access /api/v1/auth/me")
    void fullAuthFlow() throws Exception {
        RegisterRequest registerRequest = new RegisterRequest(
                "Alice@Example.com",
                "StrongPass123",
                "Alice Builder"
        );

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.refreshToken", notNullValue()))
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.expiresIn", is(900)))
                .andExpect(jsonPath("$.user.id", notNullValue()))
                .andExpect(jsonPath("$.user.email", is("alice@example.com")))
                .andExpect(jsonPath("$.user.displayName", is("Alice Builder")))
                .andReturn();

        JsonNode registerJson = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        UUID userId = UUID.fromString(registerJson.get("user").get("id").asText());
        String initialRefreshToken = registerJson.get("refreshToken").asText();

        User savedUser = userRepository.findById(userId).orElseThrow();
        assertThat(savedUser.getPasswordHash()).startsWith("$2");
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("StrongPass123");

        UserProfile savedProfile = profileRepository.findById(userId).orElseThrow();
        assertThat(savedProfile.getDisplayName()).isEqualTo("Alice Builder");

        List<RefreshToken> storedTokens = refreshTokenRepository.findAllByUserId(userId);
        assertThat(storedTokens).hasSize(1);
        assertThat(storedTokens.get(0).getTokenHash()).hasSize(64);
        assertThat(storedTokens.get(0).getTokenHash()).isNotEqualTo(initialRefreshToken);

        LoginRequest loginRequest = new LoginRequest("alice@example.com", "StrongPass123");
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.refreshToken", notNullValue()))
                .andExpect(jsonPath("$.user.email", is("alice@example.com")))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String loginAccessToken = loginJson.get("accessToken").asText();
        String loginRefreshToken = loginJson.get("refreshToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + loginAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(userId.toString())))
                .andExpect(jsonPath("$.email", is("alice@example.com")))
                .andExpect(jsonPath("$.displayName", is("Alice Builder")))
                .andExpect(jsonPath("$.createdAt", notNullValue()));

        // Refresh rotates the refresh token and returns a new pair
        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(loginRefreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.refreshToken", not(loginRefreshToken)))
                .andReturn();

        String rotatedRefreshToken = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("refreshToken").asText();
        assertThat(rotatedRefreshToken).isNotBlank();
    }

    @Test
    @DisplayName("Should detect refresh token reuse and revoke all active sessions for the user")
    void refreshTokenReuseRevokesAllTokens() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("reuse@example.com", "StrongPass123", "Reuse User"))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode registerJson = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        UUID userId = UUID.fromString(registerJson.get("user").get("id").asText());
        String firstToken = registerJson.get("refreshToken").asText();

        // Legitimate rotation: firstToken -> secondToken
        MvcResult rotateResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(firstToken))))
                .andExpect(status().isOk())
                .andReturn();
        String secondToken = objectMapper.readTree(rotateResult.getResponse().getContentAsString())
                .get("refreshToken").asText();

        // Attacker replays firstToken -> 401 and all user tokens must be revoked in DB
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(firstToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        List<RefreshToken> allTokens = refreshTokenRepository.findAllByUserId(userId);
        assertThat(allTokens).isNotEmpty();
        assertThat(allTokens).allMatch(RefreshToken::isRevoked);

        // Legitimate secondToken must now also be rejected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(secondToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should require authentication for logout, revoke owned token, and reject foreign token")
    void logoutFlow() throws Exception {
        MvcResult aliceResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice-logout@example.com", "StrongPass123", "Alice"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode aliceJson = objectMapper.readTree(aliceResult.getResponse().getContentAsString());
        String aliceAccessToken = aliceJson.get("accessToken").asText();
        String aliceRefreshToken = aliceJson.get("refreshToken").asText();

        MvcResult bobResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("bob-logout@example.com", "StrongPass123", "Bob"))))
                .andExpect(status().isCreated())
                .andReturn();
        String bobRefreshToken = objectMapper.readTree(bobResult.getResponse().getContentAsString())
                .get("refreshToken").asText();

        // Unauthenticated logout -> 401
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LogoutRequest(aliceRefreshToken))))
                .andExpect(status().isUnauthorized());

        // Alice trying to revoke Bob's refresh token -> 403
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + aliceAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LogoutRequest(bobRefreshToken))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("FORBIDDEN")));

        // Alice revoking her own refresh token -> 204
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + aliceAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LogoutRequest(aliceRefreshToken))))
                .andExpect(status().isNoContent());

        // Refreshing with logged-out token -> 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(aliceRefreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should return 409 Conflict when registering duplicate email")
    void duplicateEmailReturnsConflict() throws Exception {
        RegisterRequest first = new RegisterRequest("dup@example.com", "StrongPass123", "User One");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isCreated());

        RegisterRequest duplicate = new RegisterRequest("DUP@example.com", "AnotherPass123", "User Two");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.error", is("CONFLICT")));
    }

    @Test
    @DisplayName("Should return 400 with validation violations for invalid register input")
    void invalidRegisterPayloadReturnsBadRequest() throws Exception {
        RegisterRequest invalid = new RegisterRequest("not-an-email", "short", null);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")))
                .andExpect(jsonPath("$.violations", hasSize(3)));
    }

    @Test
    @DisplayName("Should return 401 Unauthorized on wrong password login")
    void wrongPasswordReturnsUnauthorized() throws Exception {
        RegisterRequest register = new RegisterRequest("bob@example.com", "StrongPass123", "Bob");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest wrongPass = new LoginRequest("bob@example.com", "WrongPass999");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }

    @Test
    @DisplayName("Should reject unauthenticated and invalid-token requests to /api/v1/auth/me with 401")
    void protectedMeEndpointRequiresValidToken() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }
}
