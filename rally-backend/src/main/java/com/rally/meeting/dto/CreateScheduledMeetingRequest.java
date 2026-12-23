package com.rally.meeting.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateScheduledMeetingRequest(
        @NotBlank(message = "Meeting title is required")
        @Size(min = 2, max = 140, message = "Title must be between 2 and 140 characters")
        String title,

        @Size(max = 1000, message = "Agenda or notes must not exceed 1000 characters")
        String notes,

        @NotNull(message = "Meeting start date and time is required")
        Instant scheduledAt,

        @Min(value = 15, message = "Duration must be at least 15 minutes")
        @Max(value = 480, message = "Duration must not exceed 8 hours (480 minutes)")
        Integer durationMinutes,

        Boolean notifyByEmail
) {
}
