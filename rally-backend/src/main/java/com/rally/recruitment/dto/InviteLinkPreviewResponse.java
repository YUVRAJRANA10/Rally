package com.rally.recruitment.dto;

import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.OpenRoleResponse;
import com.rally.rally.dto.OwnerSummary;

import java.util.List;
import java.util.UUID;

public record InviteLinkPreviewResponse(
        String token,
        UUID rallyId,
        String title,
        String description,
        RallyCategory category,
        RallyStatus status,
        RecruitmentStatus recruitmentStatus,
        int maxMembers,
        int currentMemberCount,
        boolean isPublic,
        String logoUrl,
        OwnerSummary owner,
        List<OpenRoleResponse> openRoles,
        boolean isMember,
        boolean hasPendingApplication,
        boolean canApply,
        String cannotApplyReason
) {
}
