package com.rally.workspace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateResourceRequest(
        @NotBlank(message = "Resource title is required")
        @Size(max = 200, message = "Title must be at most 200 characters")
        String title,
        @NotBlank(message = "Resource URL is required")
        @Size(max = 2048, message = "URL must be at most 2048 characters")
        String url,
        @Size(max = 2000, message = "Description must be at most 2000 characters")
        String description
) {
}
