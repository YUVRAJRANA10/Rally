package com.rally.recruitment.dto;

import com.rally.recruitment.domain.InvitationStatus;

import java.time.Instant;
import java.util.UUID;

public record InvitationResponse(
        UUID id,
        UUID rallyId,
        String rallyTitle,
        UUID inviteeId,
        String inviteeDisplayName,
        UUID invitedBy,
        String invitedByDisplayName,
        UUID openRoleId,
        String openRoleTitle,
        String message,
        InvitationStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt
) {
}
