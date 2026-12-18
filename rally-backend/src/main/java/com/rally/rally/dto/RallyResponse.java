package com.rally.rally.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rally.membership.domain.MemberRole;
import com.rally.membership.dto.MemberResponse;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RallyResponse(
        UUID id,
        String title,
        String description,
        OwnerSummary owner,
        RallyCategory category,
        RallyStatus status,
        RecruitmentStatus recruitmentStatus,
        int maxMembers,
        int currentMemberCount,
        Instant recruitmentDeadline,
        Instant projectDeadline,
        boolean isPublic,
        boolean isMember,
        MemberRole currentUserRole,
        List<OpenRoleResponse> openRoles,
        List<MemberResponse> members,
        Instant createdAt,
        Instant updatedAt,
        String logoUrl,
        String githubRepoUrl,
        List<RallyMediaResponse> mediaItems
) {
    public RallyResponse(
            UUID id,
            String title,
            String description,
            OwnerSummary owner,
            RallyCategory category,
            RallyStatus status,
            RecruitmentStatus recruitmentStatus,
            int maxMembers,
            int currentMemberCount,
            Instant recruitmentDeadline,
            Instant projectDeadline,
            boolean isPublic,
            boolean isMember,
            MemberRole currentUserRole,
            List<OpenRoleResponse> openRoles,
            List<MemberResponse> members,
            Instant createdAt,
            Instant updatedAt) {
        this(id, title, description, owner, category, status, recruitmentStatus,
                maxMembers, currentMemberCount, recruitmentDeadline, projectDeadline,
                isPublic, isMember, currentUserRole, openRoles, members, createdAt, updatedAt,
                null, null, List.of());
    }
}
