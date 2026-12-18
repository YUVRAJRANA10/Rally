package com.rally.media.dto;

import com.rally.media.domain.MediaPurpose;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record UploadSignatureRequest(
        @NotNull(message = "Media purpose is required")
        MediaPurpose purpose,
        UUID rallyId
) {
}
