package com.rally.meeting.dto;

import com.rally.meeting.domain.ScheduledMeetingStatus;

import java.time.Instant;
import java.util.UUID;

public record ScheduledMeetingResponse(
        UUID id,
        UUID rallyId,
        UUID createdBy,
        String createdByDisplayName,
        String createdByUsername,
        String createdByAvatarUrl,
        String title,
        String notes,
        Instant scheduledAt,
        int durationMinutes,
        ScheduledMeetingStatus status,
        UUID startedMeetingId,
        boolean canManage,
        Instant createdAt,
        Instant updatedAt
) {
}
