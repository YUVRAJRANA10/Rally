package com.rally.rally.dto;

import com.rally.task.domain.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StarterTaskRequest(
        @NotBlank(message = "Starter task title is required")
        @Size(min = 2, max = 200, message = "Starter task title must be between 2 and 200 characters")
        String title,

        @Size(max = 5000, message = "Starter task description must not exceed 5000 characters")
        String description,

        TaskPriority priority
) {
}
