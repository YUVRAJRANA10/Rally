package com.rally.workspace.dto;

import java.time.Instant;
import java.util.UUID;

public record ResourceResponse(
        UUID id,
        UUID rallyId,
        UUID addedBy,
        String addedByDisplayName,
        String addedByUsername,
        String addedByAvatarUrl,
        String title,
        String url,
        String description,
        Instant createdAt,
        boolean isFile,
        String fileName,
        Long fileSizeBytes,
        String downloadPath
) {
}
