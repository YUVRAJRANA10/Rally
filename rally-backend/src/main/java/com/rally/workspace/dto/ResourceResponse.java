package com.rally.workspace.dto;

import java.time.Instant;
import java.util.UUID;

public record ResourceResponse(
        UUID id,
        UUID rallyId,
        UUID addedBy,
        String addedByDisplayName,
        String title,
        String url,
        String description,
        Instant createdAt
) {
}
