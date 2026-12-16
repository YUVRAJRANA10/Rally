package com.rally.chat.dto;

import java.time.Instant;
import java.util.List;

public record ChatHistoryResponse(
        List<ChatMessageResponse> messages,
        boolean hasMore,
        Instant nextCursor
) {
}
