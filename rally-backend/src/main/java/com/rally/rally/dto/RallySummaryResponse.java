package com.rally.rally.dto;

import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RallySummaryResponse(
        UUID id,
        String title,
        OwnerSummary owner,
        RallyCategory category,
        RallyStatus status,
        RecruitmentStatus recruitmentStatus,
        int maxMembers,
        int currentMemberCount,
        Instant recruitmentDeadline,
        Instant projectDeadline,
        List<OpenRoleResponse> openRoles,
        Instant createdAt
) {
}
