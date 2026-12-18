package com.rally.meeting.dto;

import java.time.Instant;
import java.util.UUID;

public record MeetingResponse(
        UUID id,
        UUID rallyId,
        UUID createdBy,
        String createdByDisplayName,
        String createdByUsername,
        UUID endedBy,
        String endedByDisplayName,
        String endedByUsername,
        String livekitRoom,
        String title,
        Instant startedAt,
        Instant endedAt,
        boolean isActive,
        boolean canManage,
        Instant emptySince,
        Instant autoCloseAt
) {
}
