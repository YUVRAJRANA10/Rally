package com.rally.workspace.dto;

import com.rally.membership.dto.MemberResponse;
import com.rally.rally.dto.RallyResponse;
import com.rally.task.dto.TaskStatusCounts;

import java.util.List;

public record WorkspaceOverviewResponse(
        RallyResponse rally,
        List<MemberResponse> members,
        TaskStatusCounts taskCounts,
        List<ResourceResponse> resources,
        List<ActivityEventResponse> recentActivity
) {
}
