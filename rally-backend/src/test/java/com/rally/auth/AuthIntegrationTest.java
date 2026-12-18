package com.rally.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.domain.RefreshToken;
import com.rally.auth.domain.User;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.AuthActionTokenRepository;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.repository.ProfileRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
    private AuthActionTokenRepository authActionTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void cleanDatabase() {
        authActionTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should register user and initial profile atomically, set HttpOnly cookies on login/refresh, and access /api/v1/auth/me")
    void fullAuthFlow() throws Exception {
        RegisterRequest registerRequest = new RegisterRequest(
                "Alice@Example.com",
                "StrongPass123",
                "Alice Builder"
        );

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.tokenType").doesNotExist())
                .andExpect(jsonPath("$.expiresIn", is(900)))
                .andExpect(jsonPath("$.user.id", notNullValue()))
                .andExpect(jsonPath("$.user.email", is("alice@example.com")))
                .andExpect(jsonPath("$.user.displayName", is("Alice Builder")))
                .andExpect(jsonPath("$.user.username", is("alice-builder")))
                .andReturn();

        Cookie registerAccessCookie = registerResult.getResponse().getCookie("rally_access_token");
        Cookie registerRefreshCookie = registerResult.getResponse().getCookie("rally_refresh_token");
        assertThat(registerAccessCookie).isNotNull();
        assertThat(registerAccessCookie.isHttpOnly()).isTrue();
        assertThat(registerRefreshCookie).isNotNull();
        assertThat(registerRefreshCookie.isHttpOnly()).isTrue();

        JsonNode registerJson = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        UUID userId = UUID.fromString(registerJson.get("user").get("id").asText());
        String initialRefreshToken = registerRefreshCookie.getValue();

        User savedUser = userRepository.findById(userId).orElseThrow();
        assertThat(savedUser.getPasswordHash()).startsWith("$2");
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("StrongPass123");

        UserProfile savedProfile = profileRepository.findById(userId).orElseThrow();
        assertThat(savedProfile.getDisplayName()).isEqualTo("Alice Builder");
        assertThat(savedProfile.getUsername()).isEqualTo("alice-builder");

        List<RefreshToken> storedTokens = refreshTokenRepository.findAllByUserId(userId);
        assertThat(storedTokens).hasSize(1);
        assertThat(storedTokens.get(0).getTokenHash()).hasSize(64);
        assertThat(storedTokens.get(0).getTokenHash()).isNotEqualTo(initialRefreshToken);

        LoginRequest loginRequest = new LoginRequest("alice@example.com", "StrongPass123");
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.user.email", is("alice@example.com")))
                .andReturn();

        Cookie loginAccessCookie = loginResult.getResponse().getCookie("rally_access_token");
        Cookie loginRefreshCookie = loginResult.getResponse().getCookie("rally_refresh_token");
        assertThat(loginAccessCookie).isNotNull();
        assertThat(loginRefreshCookie).isNotNull();

        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(loginAccessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(userId.toString())))
                .andExpect(jsonPath("$.email", is("alice@example.com")))
                .andExpect(jsonPath("$.displayName", is("Alice Builder")))
                .andExpect(jsonPath("$.createdAt", notNullValue()));

        // Refresh rotates the refresh cookie and sets new HttpOnly cookies
        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(loginRefreshCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.user.email", is("alice@example.com")))
                .andReturn();

        Cookie rotatedAccessCookie = refreshResult.getResponse().getCookie("rally_access_token");
        Cookie rotatedRefreshCookie = refreshResult.getResponse().getCookie("rally_refresh_token");
        assertThat(rotatedAccessCookie).isNotNull();
        assertThat(rotatedRefreshCookie).isNotNull();
        assertThat(rotatedRefreshCookie.getValue()).isNotEqualTo(loginRefreshCookie.getValue());
    }

    @Test
    @DisplayName("Should detect refresh token reuse and revoke all active sessions for the user")
    void refreshTokenReuseRevokesAllTokens() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("reuse@example.com", "StrongPass123", "Reuse User"))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode registerJson = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        UUID userId = UUID.fromString(registerJson.get("user").get("id").asText());
        Cookie firstRefreshCookie = registerResult.getResponse().getCookie("rally_refresh_token");
        assertThat(firstRefreshCookie).isNotNull();

        // Legitimate rotation: firstToken -> secondToken
        MvcResult rotateResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(firstRefreshCookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie secondRefreshCookie = rotateResult.getResponse().getCookie("rally_refresh_token");
        assertThat(secondRefreshCookie).isNotNull();

        // Attacker replays firstToken -> 401 and all user tokens must be revoked in DB
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(firstRefreshCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        List<RefreshToken> allTokens = refreshTokenRepository.findAllByUserId(userId);
        assertThat(allTokens).isNotEmpty();
        assertThat(allTokens).allMatch(RefreshToken::isRevoked);

        // Legitimate secondToken must now also be rejected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(secondRefreshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should revoke refresh cookie and clear cookies on logout even without access cookie, while rejecting foreign token when authenticated")
    void logoutFlow() throws Exception {
        MvcResult aliceResult = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice-logout@example.com", "StrongPass123", "Alice"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie aliceAccessCookie = aliceResult.getResponse().getCookie("rally_access_token");
        Cookie aliceRefreshCookie = aliceResult.getResponse().getCookie("rally_refresh_token");

        MvcResult bobResult = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("bob-logout@example.com", "StrongPass123", "Bob"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID bobId = UUID.fromString(objectMapper.readTree(bobResult.getResponse().getContentAsString())
                .get("user").get("id").asText());
        Cookie bobRefreshCookie = bobResult.getResponse().getCookie("rally_refresh_token");

        // Logout with expired/missing access cookie still revokes presented refresh cookie and clears cookies -> 204
        MvcResult bobLogoutResult = mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(bobRefreshCookie))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(bobLogoutResult.getResponse().getCookie("rally_access_token").getMaxAge()).isZero();
        assertThat(bobLogoutResult.getResponse().getCookie("rally_refresh_token").getMaxAge()).isZero();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(bobRefreshCookie))
                .andExpect(status().isUnauthorized());

        // Re-login Bob for ownership conflict check
        MvcResult bobLoginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("bob-logout@example.com", "StrongPass123"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie bobFreshRefreshCookie = bobLoginResult.getResponse().getCookie("rally_refresh_token");

        // Alice trying to revoke Bob's refresh cookie while authenticated as Alice -> 403, preserves Bob's token, still clears cookies
        MvcResult aliceForbiddenLogout = mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(aliceAccessCookie, bobFreshRefreshCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("FORBIDDEN")))
                .andReturn();
        assertThat(aliceForbiddenLogout.getResponse().getCookie("rally_access_token").getMaxAge()).isZero();
        assertThat(aliceForbiddenLogout.getResponse().getCookie("rally_refresh_token").getMaxAge()).isZero();
        assertThat(refreshTokenRepository.findAllByUserId(bobId)).anyMatch(token -> !token.isRevoked());

        // Alice revoking her own refresh cookie -> 204 and clears cookies
        MvcResult aliceLogoutResult = mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .cookie(aliceAccessCookie, aliceRefreshCookie))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(aliceLogoutResult.getResponse().getCookie("rally_access_token").getMaxAge()).isZero();
        assertThat(aliceLogoutResult.getResponse().getCookie("rally_refresh_token").getMaxAge()).isZero();

        // Refreshing with logged-out token -> 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(csrf())
                        .cookie(aliceRefreshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should return 409 Conflict when registering duplicate email")
    void duplicateEmailReturnsConflict() throws Exception {
        RegisterRequest first = new RegisterRequest("dup@example.com", "StrongPass123", "User One");
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isCreated());

        RegisterRequest duplicate = new RegisterRequest("DUP@example.com", "AnotherPass123", "User Two");
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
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
                        .with(csrf())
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
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest wrongPass = new LoginRequest("bob@example.com", "WrongPass999");
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }

    @Test
    @DisplayName("Should reject unauthenticated and invalid-cookie requests to /api/v1/auth/me with 401")
    void protectedMeEndpointRequiresValidToken() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));

        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new Cookie("rally_access_token", "invalid.jwt.token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("UNAUTHORIZED")));
    }
}
