package com.rally.recruitment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record SendInvitationRequest(
        @NotNull(message = "Invitee ID is required")
        UUID inviteeId,
        UUID openRoleId,
        @Size(max = 2000, message = "Message must be at most 2000 characters")
        String message,
        Instant expiresAt
) {
}
