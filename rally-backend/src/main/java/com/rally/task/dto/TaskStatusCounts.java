package com.rally.task.dto;

public record TaskStatusCounts(
        long todo,
        long inProgress,
        long done
) {
}
