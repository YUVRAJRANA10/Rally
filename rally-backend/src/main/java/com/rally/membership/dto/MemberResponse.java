package com.rally.membership.dto;

import com.rally.membership.domain.MemberRole;

import java.time.Instant;
import java.util.UUID;

public record MemberResponse(
        UUID userId,
        String displayName,
        String username,
        String avatarUrl,
        MemberRole role,
        Instant joinedAt
) {
    public MemberResponse(
            UUID userId,
            String displayName,
            String username,
            MemberRole role,
            Instant joinedAt) {
        this(userId, displayName, username, null, role, joinedAt);
    }
}
