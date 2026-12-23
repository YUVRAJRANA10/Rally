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
        String assigneeAvatarUrl,
        UUID createdBy,
        String createdByDisplayName,
        String createdByUsername,
        String createdByAvatarUrl,
        Instant dueDate,
        String githubRepo,
        Integer githubIssueNumber,
        Integer githubPrNumber,
        String githubUrl,
        String githubState,
        Instant createdAt,
        Instant updatedAt
) {
}
