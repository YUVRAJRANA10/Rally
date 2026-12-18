package com.rally.meeting.dto;

import java.util.UUID;

public record MeetingStatusEvent(
        String eventType,
        UUID rallyId,
        MeetingResponse meeting
) {
}
