package com.rally.task.dto;

import com.rally.task.domain.TaskPriority;
import com.rally.task.domain.TaskStatus;

import java.time.Instant;
import java.util.UUID;

public record TaskResponse(
        UUID id,
        UUID rallyId,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        UUID assigneeId,
        String assigneeDisplayName,
        String assigneeUsername,
        UUID createdBy,
        String createdByDisplayName,
        String createdByUsername,
        Instant dueDate,
        Instant createdAt,
        Instant updatedAt
) {
}
