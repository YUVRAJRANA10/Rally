package com.rally.workspace.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ActivityEventResponse(
        UUID id,
        UUID rallyId,
        UUID actorId,
        String actorDisplayName,
        String eventType,
        String summary,
        Map<String, Object> metadata,
        Instant createdAt
) {
}
