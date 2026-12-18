package com.rally.meeting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.meeting.service.LiveKitConfigProperties;
import com.rally.meeting.service.LiveKitTokenService;
import com.rally.shared.exception.ServiceUnavailableException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveKitTokenServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Should normalize client WebSocket and server Twirp HTTP URLs and clamp TTL to 1 hour")
    void urlNormalizationAndConfiguration() {
        LiveKitConfigProperties cloudProps = new LiveKitConfigProperties(
                "https://rally-team.livekit.cloud/",
                "APIkey123",
                "super-secret-livekit-key-32-chars-min",
                7200,
                300
        );
        assertThat(cloudProps.isConfigured()).isTrue();
        assertThat(cloudProps.getClientWsUrl()).isEqualTo("wss://rally-team.livekit.cloud");
        assertThat(cloudProps.getServerHttpUrl()).isEqualTo("https://rally-team.livekit.cloud");
        assertThat(cloudProps.getTokenTtlSeconds()).isEqualTo(3600);

        LiveKitConfigProperties localWsProps = new LiveKitConfigProperties(
                "ws://localhost:7880/",
                "devkey",
                "secret",
                1800,
                120
        );
        assertThat(localWsProps.isConfigured()).isTrue();
        assertThat(localWsProps.getClientWsUrl()).isEqualTo("ws://localhost:7880");
        assertThat(localWsProps.getServerHttpUrl()).isEqualTo("http://localhost:7880");

        LiveKitConfigProperties unconfigured = new LiveKitConfigProperties("", "", "", 3600, 300);
        assertThat(unconfigured.isConfigured()).isFalse();

        assertThatThrownBy(() -> new LiveKitConfigProperties("ftp://invalid-host", "k", "s", 3600, 300))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Should mint valid HS256 participant and room admin LiveKit JWTs and reject when unconfigured")
    void mintParticipantAndAdminTokens() throws Exception {
        String apiKey = "APIRallyTestKey";
        String secret = "rally-test-livekit-secret-key-at-least-32-bytes";
        LiveKitConfigProperties props = new LiveKitConfigProperties(
                "wss://rally.livekit.cloud",
                apiKey,
                secret,
                3600,
                300
        );
        LiveKitTokenService tokenService = new LiveKitTokenService(props, objectMapper);

        UUID userId = UUID.randomUUID();
        String roomName = "rally-" + UUID.randomUUID();
        LiveKitTokenService.IssuedParticipantToken issued = tokenService.createParticipantToken(
                roomName,
                userId,
                "Yuvraj Singh",
                "yuvraj-singh",
                true
        );

        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Claims parsed = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(issued.token())
                .getPayload();

        assertThat(parsed.getIssuer()).isEqualTo(apiKey);
        assertThat(parsed.getSubject()).isEqualTo(userId.toString());
        assertThat(parsed.get("name", String.class)).isEqualTo("Yuvraj Singh");

        JsonNode metadata = objectMapper.readTree(parsed.get("metadata", String.class));
        assertThat(metadata.get("username").asText()).isEqualTo("yuvraj-singh");
        assertThat(metadata.get("role").asText()).isEqualTo("OWNER");

        @SuppressWarnings("unchecked")
        var videoGrant = parsed.get("video", java.util.Map.class);
        assertThat(videoGrant.get("room")).isEqualTo(roomName);
        assertThat(videoGrant.get("roomJoin")).isEqualTo(true);
        assertThat(videoGrant.get("roomCreate")).isEqualTo(true);
        assertThat(videoGrant.get("canPublish")).isEqualTo(true);
        assertThat(videoGrant.get("canSubscribe")).isEqualTo(true);
        assertThat(videoGrant.get("canPublishData")).isEqualTo(true);

        String adminJwt = tokenService.createRoomAdminToken(roomName);
        Claims adminClaims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(adminJwt)
                .getPayload();
        @SuppressWarnings("unchecked")
        var adminGrant = adminClaims.get("video", java.util.Map.class);
        assertThat(adminGrant.get("roomAdmin")).isEqualTo(true);
        assertThat(adminGrant.get("roomCreate")).isEqualTo(true);
        assertThat(adminGrant.get("room")).isEqualTo(roomName);

        // Also supports short self-hosted devkey/secret without WeakKeyException
        LiveKitConfigProperties devProps = new LiveKitConfigProperties(
                "ws://localhost:7880", "devkey", "secret", 900, 300);
        String devToken = new LiveKitTokenService(devProps, objectMapper)
                .createParticipantToken("dev-room", userId, "Dev", "dev", false)
                .token();
        String[] parts = devToken.split("\\.");
        assertThat(parts).hasSize(3);
        JsonNode devPayload = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
        assertThat(devPayload.get("iss").asText()).isEqualTo("devkey");
        assertThat(devPayload.get("video").get("room").asText()).isEqualTo("dev-room");

        LiveKitTokenService unconfiguredService = new LiveKitTokenService(
                new LiveKitConfigProperties("", "", "", 3600, 300),
                objectMapper
        );
        assertThatThrownBy(() -> unconfiguredService.createParticipantToken("r", userId, "A", "a", false))
                .isInstanceOf(ServiceUnavailableException.class);
    }
}
