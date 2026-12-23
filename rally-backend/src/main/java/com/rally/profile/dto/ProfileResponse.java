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
        String linkedinUrl,
        Availability availability,
        List<String> availableDays,
        List<SkillResponse> skills,
        Instant updatedAt
) {
    public ProfileResponse(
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
        this(
                userId,
                displayName,
                username,
                bio,
                avatarUrl,
                githubUrl,
                portfolioUrl,
                null,
                availability,
                List.of(),
                skills,
                updatedAt
        );
    }
}
