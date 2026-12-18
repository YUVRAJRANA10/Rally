package com.rally.rally.dto;

import java.util.UUID;

public record RallyMediaResponse(
        UUID id,
        String imageUrl,
        String caption,
        int displayOrder
) {
}
