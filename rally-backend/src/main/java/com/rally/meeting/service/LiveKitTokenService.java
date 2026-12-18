package com.rally.meeting.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.shared.exception.ServiceUnavailableException;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class LiveKitTokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int ADMIN_TOKEN_TTL_SECONDS = 60;

    private final LiveKitConfigProperties config;
    private final ObjectMapper objectMapper;

    public LiveKitTokenService(LiveKitConfigProperties config, ObjectMapper objectMapper) {
        this.config = config;
        this.objectMapper = objectMapper;
    }

    public IssuedParticipantToken createParticipantToken(
            String roomName,
            UUID userId,
            String displayName,
            String username,
            boolean isOwner) {
        requireConfigured();

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(config.getTokenTtlSeconds());

        Map<String, Object> videoGrant = new LinkedHashMap<>();
        videoGrant.put("roomJoin", true);
        videoGrant.put("roomCreate", true);
        videoGrant.put("room", roomName);
        videoGrant.put("canPublish", true);
        videoGrant.put("canSubscribe", true);
        videoGrant.put("canPublishData", true);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("userId", userId.toString());
        if (username != null && !username.isBlank()) {
            metadata.put("username", username);
        }
        metadata.put("role", isOwner ? "OWNER" : "MEMBER");

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", config.getApiKey());
        claims.put("sub", userId.toString());
        claims.put("name", displayName);
        claims.put("metadata", writeJson(metadata));
        claims.put("nbf", now.getEpochSecond() - 5);
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", expiresAt.getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());
        claims.put("video", videoGrant);

        return new IssuedParticipantToken(signJwt(claims), expiresAt);
    }

    public String createRoomAdminToken(String roomName) {
        requireConfigured();

        Instant now = Instant.now();
        Map<String, Object> videoGrant = new LinkedHashMap<>();
        videoGrant.put("roomCreate", true);
        videoGrant.put("roomAdmin", true);
        videoGrant.put("roomList", true);
        if (roomName != null && !roomName.isBlank()) {
            videoGrant.put("room", roomName);
        }

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", config.getApiKey());
        claims.put("nbf", now.getEpochSecond() - 5);
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.getEpochSecond() + ADMIN_TOKEN_TTL_SECONDS);
        claims.put("jti", UUID.randomUUID().toString());
        claims.put("video", videoGrant);

        return signJwt(claims);
    }

    private void requireConfigured() {
        if (!config.isConfigured()) {
            throw new ServiceUnavailableException(
                    "LiveKit meeting infrastructure is not configured on this server",
                    "MEETINGS_NOT_CONFIGURED"
            );
        }
    }

    private String signJwt(Map<String, Object> claims) {
        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String encodedHeader = encoder.encodeToString(writeJson(header).getBytes(StandardCharsets.UTF_8));
        String encodedPayload = encoder.encodeToString(writeJson(claims).getBytes(StandardCharsets.UTF_8));
        String signingInput = encodedHeader + "." + encodedPayload;

        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(
                    config.getApiSecret().getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGORITHM
            );
            mac.init(keySpec);
            String signature = encoder.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
            return signingInput + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign LiveKit access token", ex);
        }
    }

    private String writeJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize LiveKit token payload", ex);
        }
    }

    public record IssuedParticipantToken(String token, Instant expiresAt) {
    }
}
