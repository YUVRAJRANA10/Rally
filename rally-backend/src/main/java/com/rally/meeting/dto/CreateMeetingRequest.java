package com.rally.meeting.dto;

import jakarta.validation.constraints.Size;

public record CreateMeetingRequest(
        @Size(max = 120, message = "Meeting title must be at most 120 characters")
        String title
) {
}
