package com.rally.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record UserIdentityResponse(
        UUID id,
        String email,
        String displayName,
        String username,
        Instant createdAt
) {
}
