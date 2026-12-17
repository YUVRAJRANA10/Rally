package com.rally.profile.dto;

import com.rally.profile.domain.Availability;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;
import java.util.Set;

public record UpdateProfileRequest(
        @NotBlank(message = "Display name is required")
        @Size(min = 2, max = 80, message = "Display name must be between 2 and 80 characters")
        String displayName,

        @Size(max = 2000, message = "Bio must not exceed 2000 characters")
        String bio,

        @Size(max = 2048, message = "Avatar URL must not exceed 2048 characters")
        @Pattern(regexp = "^$|https?://.*", message = "Avatar URL must start with http:// or https://")
        String avatarUrl,

        @Size(max = 2048, message = "GitHub URL must not exceed 2048 characters")
        @Pattern(regexp = "^$|https?://.*", message = "GitHub URL must start with http:// or https://")
        String githubUrl,

        @Size(max = 2048, message = "Portfolio URL must not exceed 2048 characters")
        @Pattern(regexp = "^$|https?://.*", message = "Portfolio URL must start with http:// or https://")
        String portfolioUrl,

        Availability availability,

        @Size(max = 20, message = "You can select at most 20 skills")
        Set<Integer> skillIds,

        @Size(min = 3, max = 30, message = "Username must be between 3 and 30 characters")
        @Pattern(
                regexp = "^[a-z0-9][a-z0-9_-]{1,28}[a-z0-9]$",
                message = "Username must use 3-30 lowercase letters, numbers, hyphens, or underscores, and start/end with a letter or number"
        )
        String username
) {
    public UpdateProfileRequest {
        if (username != null) {
            String trimmed = username.trim().toLowerCase(Locale.ROOT);
            username = trimmed.startsWith("@") ? trimmed.substring(1) : trimmed;
        }
    }
}
