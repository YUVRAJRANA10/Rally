package com.rally.rally.dto;

import com.rally.rally.domain.RecruitmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateRecruitmentStatusRequest(
        @NotNull(message = "Recruitment status is required")
        RecruitmentStatus recruitmentStatus
) {
}
