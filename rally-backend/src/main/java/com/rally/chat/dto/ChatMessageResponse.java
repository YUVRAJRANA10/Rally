package com.rally.chat.dto;

import java.time.Instant;
import java.util.UUID;

public record ChatMessageResponse(
        UUID id,
        UUID rallyId,
        UUID senderId,
        String senderDisplayName,
        String senderUsername,
        String senderAvatarUrl,
        String content,
        boolean isDeleted,
        Instant createdAt,
        Instant editedAt
) {
}
