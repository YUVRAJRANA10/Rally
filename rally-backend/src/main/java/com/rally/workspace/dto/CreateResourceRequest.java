package com.rally.workspace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateResourceRequest(
        @NotBlank(message = "Resource title is required")
        @Size(max = 200, message = "Title must be at most 200 characters")
        String title,
        @Size(max = 2048, message = "URL must be at most 2048 characters")
        String url,
        @Size(max = 2000, message = "Description must be at most 2000 characters")
        String description,
        @Size(max = 512, message = "File identifier must be at most 512 characters")
        String filePublicId,
        @Size(max = 20, message = "File resource type must be at most 20 characters")
        String fileResourceType,
        @Size(max = 20, message = "File format must be at most 20 characters")
        String fileFormat,
        @Size(max = 255, message = "Original filename must be at most 255 characters")
        String originalFilename,
        Long fileSizeBytes
) {
    public CreateResourceRequest(String title, String url, String description) {
        this(title, url, description, null, null, null, null, null);
    }
}
