package com.rally.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record UserIdentityResponse(
        UUID id,
        String email,
        String displayName,
        String username,
        String avatarUrl,
        boolean emailVerified,
        boolean hasPassword,
        Instant createdAt
) {
    public UserIdentityResponse(UUID id, String email, String displayName, String username, Instant createdAt) {
        this(id, email, displayName, username, null, true, true, createdAt);
    }

    public UserIdentityResponse(
            UUID id,
            String email,
            String displayName,
            String username,
            boolean emailVerified,
            boolean hasPassword,
            Instant createdAt) {
        this(id, email, displayName, username, null, emailVerified, hasPassword, createdAt);
    }
}
