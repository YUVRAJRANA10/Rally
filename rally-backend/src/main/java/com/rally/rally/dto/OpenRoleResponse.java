package com.rally.rally.dto;

import com.rally.profile.dto.SkillResponse;

import java.util.List;
import java.util.UUID;

public record OpenRoleResponse(
        UUID id,
        String title,
        String description,
        int slotsTotal,
        int slotsFilled,
        int slotsAvailable,
        boolean isFilled,
        List<SkillResponse> requiredSkills
) {
}
