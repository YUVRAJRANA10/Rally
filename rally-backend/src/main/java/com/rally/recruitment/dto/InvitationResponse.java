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
        String inviteeUsername,
        String inviteeAvatarUrl,
        UUID invitedBy,
        String invitedByDisplayName,
        String invitedByUsername,
        String invitedByAvatarUrl,
        UUID openRoleId,
        String openRoleTitle,
        String message,
        InvitationStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt
) {
}
