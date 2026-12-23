package com.rally.recruitment.dto;

import java.time.Instant;
import java.util.UUID;

public record InviteLinkResponse(
        boolean active,
        UUID id,
        UUID rallyId,
        String token,
        Instant createdAt
) {
    public static InviteLinkResponse inactive(UUID rallyId) {
        return new InviteLinkResponse(false, null, rallyId, null, null);
    }
}
