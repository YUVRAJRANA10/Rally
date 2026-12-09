package com.rally.recruitment.dto;

import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SubmitApplicationRequest(
        UUID openRoleId,
        @Size(max = 2000, message = "Message must be at most 2000 characters")
        String message
) {
}
