package com.rally.rally.dto;

import java.util.UUID;

public record OwnerSummary(
        UUID id,
        String displayName,
        String username,
        String avatarUrl
) {
    public OwnerSummary(UUID id, String displayName, String username) {
        this(id, displayName, username, null);
    }
}
