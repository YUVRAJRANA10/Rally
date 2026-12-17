package com.rally.profile.dto;

import com.rally.profile.domain.Availability;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProfileResponse(
        UUID userId,
        String displayName,
        String username,
        String bio,
        String avatarUrl,
        String githubUrl,
        String portfolioUrl,
        Availability availability,
        List<SkillResponse> skills,
        Instant updatedAt
) {
}
