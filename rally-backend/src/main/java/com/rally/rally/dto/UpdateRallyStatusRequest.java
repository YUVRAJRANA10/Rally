package com.rally.rally.dto;

import com.rally.rally.domain.RallyStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateRallyStatusRequest(
        @NotNull(message = "Status is required")
        RallyStatus status
) {
}
