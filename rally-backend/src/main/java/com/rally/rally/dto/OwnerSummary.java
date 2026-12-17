package com.rally.rally.dto;

import java.util.UUID;

public record OwnerSummary(
        UUID id,
        String displayName,
        String username
) {
}
