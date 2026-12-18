package com.rally.meeting.dto;

import java.time.Instant;

public record MeetingParticipantResponse(
        String identity,
        String name,
        String state,
        boolean audioMuted,
        boolean videoEnabled,
        Instant joinedAt
) {
}
