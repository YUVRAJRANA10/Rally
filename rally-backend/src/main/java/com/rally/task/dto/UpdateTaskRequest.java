package com.rally.task.dto;

import com.rally.task.domain.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record UpdateTaskRequest(
        @NotBlank(message = "Task title is required")
        @Size(max = 200, message = "Title must be at most 200 characters")
        String title,
        @Size(max = 5000, message = "Description must be at most 5000 characters")
        String description,
        TaskPriority priority,
        UUID assigneeId,
        Instant dueDate
) {
}
