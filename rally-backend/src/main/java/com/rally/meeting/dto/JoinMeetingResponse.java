package com.rally.meeting.dto;

import java.time.Instant;

public record JoinMeetingResponse(
        MeetingResponse meeting,
        String livekitUrl,
        String livekitToken,
        Instant expiresAt,
        boolean canManage
) {
}
