package com.rally.shared.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String TEST_SECRET = "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";

    @Test
    @DisplayName("Should generate valid token and extract userId and email claims")
    void generateAndValidateToken() {
        JwtService jwtService = new JwtService(TEST_SECRET, 900_000L, 2_592_000_000L);
        UUID userId = UUID.randomUUID();
        String email = "alice@example.com";

        String token = jwtService.generateAccessToken(userId, email);

        assertThat(jwtService.validateToken(token)).isTrue();
        assertThat(jwtService.extractUserId(token)).isEqualTo(userId);
        assertThat(jwtService.extractEmail(token)).isEqualTo(email);
    }

    @Test
    @DisplayName("Should reject tampered token")
    void rejectTamperedToken() {
        JwtService jwtService = new JwtService(TEST_SECRET, 900_000L, 2_592_000_000L);
        String token = jwtService.generateAccessToken(UUID.randomUUID(), "alice@example.com");
        String tamperedToken = token.substring(0, token.length() - 4) + "abcd";

        assertThat(jwtService.validateToken(tamperedToken)).isFalse();
    }

    @Test
    @DisplayName("Should reject expired token")
    void rejectExpiredToken() {
        JwtService jwtService = new JwtService(TEST_SECRET, -1_000L, 2_592_000_000L);
        String expiredToken = jwtService.generateAccessToken(UUID.randomUUID(), "alice@example.com");

        assertThat(jwtService.validateToken(expiredToken)).isFalse();
    }
}
