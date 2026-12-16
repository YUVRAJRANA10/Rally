package com.rally.chat.dto;

import java.time.Instant;

public record UnreadChatResponse(
        long unreadCount,
        Instant lastReadAt
) {
}
