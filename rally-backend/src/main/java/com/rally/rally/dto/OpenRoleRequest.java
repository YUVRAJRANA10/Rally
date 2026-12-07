package com.rally.rally.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record OpenRoleRequest(
        @NotBlank(message = "Role title is required")
        @Size(min = 2, max = 80, message = "Role title must be between 2 and 80 characters")
        String title,

        @Size(max = 1000, message = "Role description must not exceed 1000 characters")
        String description,

        @Min(value = 1, message = "Role slots must be at least 1")
        @Max(value = 50, message = "Role slots cannot exceed 50")
        Integer slotsTotal,

        Set<Integer> requiredSkillIds
) {
}
