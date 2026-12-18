package com.rally.recruitment.dto;

import com.rally.recruitment.domain.ApplicationStatus;

import java.time.Instant;
import java.util.UUID;

public record ApplicationResponse(
        UUID id,
        UUID rallyId,
        String rallyTitle,
        UUID applicantId,
        String applicantDisplayName,
        String applicantUsername,
        String applicantAvatarUrl,
        UUID openRoleId,
        String openRoleTitle,
        String message,
        ApplicationStatus status,
        UUID reviewedBy,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
