package com.rally.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSkillRequest(
        @NotBlank(message = "Skill name is required")
        @Size(min = 1, max = 60, message = "Skill name must be between 1 and 60 characters")
        String name
) {
}
