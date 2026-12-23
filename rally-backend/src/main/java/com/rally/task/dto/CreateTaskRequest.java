package com.rally.task.dto;

import com.rally.task.domain.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record CreateTaskRequest(
        @NotBlank(message = "Task title is required")
        @Size(max = 200, message = "Title must be at most 200 characters")
        String title,
        @Size(max = 5000, message = "Description must be at most 5000 characters")
        String description,
        TaskPriority priority,
        UUID assigneeId,
        Instant dueDate,
        @Size(max = 150, message = "GitHub repository must not exceed 150 characters")
        String githubRepo,
        @Positive(message = "GitHub issue number must be positive")
        Integer githubIssueNumber,
        @Positive(message = "GitHub PR number must be positive")
        Integer githubPrNumber,
        @Size(max = 500, message = "GitHub URL must not exceed 500 characters")
        String githubUrl,
        @Size(max = 20, message = "GitHub state must not exceed 20 characters")
        String githubState
) {
    public CreateTaskRequest(
            String title,
            String description,
            TaskPriority priority,
            UUID assigneeId,
            Instant dueDate) {
        this(title, description, priority, assigneeId, dueDate, null, null, null, null, null);
    }
}
