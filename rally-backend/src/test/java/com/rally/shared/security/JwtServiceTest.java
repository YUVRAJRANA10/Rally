package com.rally.shared.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = "cmFsbHktdGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5ISE=";

    @Test
    @DisplayName("Should generate valid HS256 token and extract userId and email claims")
    void generateAndValidateToken() {
        JwtService jwtService = new JwtService(TEST_SECRET, 900_000L, 2_592_000_000L);
        UUID userId = UUID.randomUUID();
        String email = "alice@example.com";

        String token = jwtService.generateAccessToken(userId, email);

        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET));
        String headerAlg = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getHeader().getAlgorithm();

        assertThat(headerAlg).isEqualTo("HS256");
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

    @Test
    @DisplayName("Should reject token signed with non-HS256 algorithm such as HS512")
    void rejectNonHs256Token() {
        String longBase64Secret = Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
        JwtService jwtService = new JwtService(longBase64Secret, 900_000L, 2_592_000_000L);

        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(longBase64Secret));
        String hs512Token = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "alice@example.com")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(key, Jwts.SIG.HS512)
                .compact();

        assertThat(jwtService.validateToken(hs512Token)).isFalse();
    }

    @Test
    @DisplayName("Should fail fast when secret is blank, invalid Base64, or shorter than 256 bits")
    void rejectInvalidSecrets() {
        assertThatThrownBy(() -> new JwtService("   ", 900_000L, 2_592_000_000L))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new JwtService("not!valid!base64!", 900_000L, 2_592_000_000L))
                .isInstanceOf(IllegalStateException.class);

        String shortBase64 = Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new JwtService(shortBase64, 900_000L, 2_592_000_000L))
                .isInstanceOf(IllegalStateException.class);
    }
}
