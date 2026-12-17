package com.rally.profile.dto;

import com.rally.profile.domain.Availability;

import java.util.List;
import java.util.UUID;

public record BuilderSummaryResponse(
        UUID userId,
        String displayName,
        String username,
        String avatarUrl,
        Availability availability,
        List<SkillResponse> skills
) {
}
