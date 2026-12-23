package com.rally.workspace.controller;

import com.rally.membership.service.MembershipService;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.pagination.PagedResponse;
import com.rally.shared.security.SecurityUtils;
import com.rally.task.service.TaskService;
import com.rally.workspace.dto.ActivityEventResponse;
import com.rally.workspace.dto.CreateResourceRequest;
import com.rally.workspace.dto.ResourceResponse;
import com.rally.workspace.dto.WorkspaceOverviewResponse;
import com.rally.workspace.service.ActivityService;
import com.rally.workspace.service.ResourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rallies/{rallyId}")
@PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
@Tag(name = "Workspace", description = "Member-only rally workspace overview, shared resources, and activity feed")
public class WorkspaceController {

    private final RallyQueryService rallyQueryService;
    private final MembershipService membershipService;
    private final TaskService taskService;
    private final ResourceService resourceService;
    private final ActivityService activityService;

    public WorkspaceController(
            RallyQueryService rallyQueryService,
            MembershipService membershipService,
            TaskService taskService,
            ResourceService resourceService,
            ActivityService activityService) {
        this.rallyQueryService = rallyQueryService;
        this.membershipService = membershipService;
        this.taskService = taskService;
        this.resourceService = resourceService;
        this.activityService = activityService;
    }

    @GetMapping("/workspace")
    @Operation(summary = "Get workspace overview for an active rally member")
    public ResponseEntity<WorkspaceOverviewResponse> getWorkspaceOverview(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(new WorkspaceOverviewResponse(
                rallyQueryService.getRally(rallyId, currentUserId),
                membershipService.getActiveMembers(rallyId),
                taskService.getStatusCounts(rallyId),
                resourceService.listResources(rallyId),
                activityService.getActivity(rallyId, 0, 20).content()
        ));
    }

    @GetMapping("/activity")
    @Operation(summary = "Get paginated workspace activity feed")
    public ResponseEntity<PagedResponse<ActivityEventResponse>> getActivity(
            @PathVariable UUID rallyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(activityService.getActivity(rallyId, page, size));
    }

    @GetMapping("/resources")
    @Operation(summary = "List shared workspace resources")
    public ResponseEntity<List<ResourceResponse>> listResources(@PathVariable UUID rallyId) {
        return ResponseEntity.ok(resourceService.listResources(rallyId));
    }

    @PostMapping("/resources")
    @Operation(summary = "Add a shared resource link to the workspace")
    public ResponseEntity<ResourceResponse> addResource(
            @PathVariable UUID rallyId,
            @Valid @RequestBody CreateResourceRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(resourceService.addResource(rallyId, currentUserId, request));
    }

    @DeleteMapping("/resources/{resourceId}")
    @Operation(summary = "Delete a workspace resource (creator or rally owner)")
    public ResponseEntity<Void> deleteResource(
            @PathVariable UUID rallyId,
            @PathVariable UUID resourceId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        resourceService.deleteResource(rallyId, resourceId, currentUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/resources/{resourceId}/download")
    @Operation(summary = "Download a private uploaded workspace resource file (active members only)")
    public ResponseEntity<byte[]> downloadResource(
            @PathVariable UUID rallyId,
            @PathVariable UUID resourceId) {
        ResourceService.DownloadedResourceFile file = resourceService.downloadResourceFile(rallyId, resourceId);
        org.springframework.http.ContentDisposition disposition = org.springframework.http.ContentDisposition
                .attachment()
                .filename(file.filename(), java.nio.charset.StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(file.bytes());
    }
}
