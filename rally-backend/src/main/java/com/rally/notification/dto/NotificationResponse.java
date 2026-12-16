package com.rally.notification.dto;

import com.rally.notification.domain.NotificationType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID rallyId,
        NotificationType type,
        String title,
        String body,
        boolean isRead,
        Instant createdAt,
        Instant readAt,
        Map<String, Object> metadata
) {
}
