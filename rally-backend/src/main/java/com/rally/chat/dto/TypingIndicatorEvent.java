package com.rally.chat.dto;

import java.util.UUID;

public record TypingIndicatorEvent(
        UUID rallyId,
        UUID userId,
        String displayName,
        boolean typing
) {
}
