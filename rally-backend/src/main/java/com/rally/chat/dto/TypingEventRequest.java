package com.rally.chat.dto;

import java.util.UUID;

public record TypingEventRequest(
        boolean typing
) {
}
