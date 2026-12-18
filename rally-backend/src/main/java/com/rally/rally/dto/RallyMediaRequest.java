package com.rally.rally.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RallyMediaRequest(
        @NotBlank(message = "Media image URL is required")
        @Size(max = 2048, message = "Image URL must not exceed 2048 characters")
        String imageUrl,

        @Size(max = 160, message = "Caption must not exceed 160 characters")
        String caption
) {
}
