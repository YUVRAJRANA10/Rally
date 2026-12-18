package com.rally.github.controller;

import com.rally.github.dto.GitHubRepoOverviewResponse;
import com.rally.github.service.GitHubWorkspaceService;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.UpdateRallyGithubRequest;
import com.rally.rally.service.RallyService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rallies/{rallyId}/github")
@Tag(name = "GitHub", description = "Member-only GitHub repository linkage and live commits/PRs/issues feed")
public class GitHubController {

    private final GitHubWorkspaceService gitHubWorkspaceService;
    private final RallyService rallyService;

    public GitHubController(GitHubWorkspaceService gitHubWorkspaceService, RallyService rallyService) {
        this.gitHubWorkspaceService = gitHubWorkspaceService;
        this.rallyService = rallyService;
    }

    @GetMapping
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Get linked GitHub repository details, recent commits, PRs, and open issues")
    public ResponseEntity<GitHubRepoOverviewResponse> getOverview(
            @PathVariable UUID rallyId,
            @RequestParam(defaultValue = "false") boolean refresh) {
        return ResponseEntity.ok(gitHubWorkspaceService.getRepositoryOverview(rallyId, refresh));
    }

    @PatchMapping
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Link or unlink a GitHub repository on this rally (owner only)")
    public ResponseEntity<RallyResponse> updateLinkedRepo(
            @PathVariable UUID rallyId,
            @Valid @RequestBody UpdateRallyGithubRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        RallyResponse updated = rallyService.updateGithubRepo(rallyId, currentUserId, request);
        if (updated.githubRepoUrl() != null && updated.githubRepoUrl().startsWith("https://github.com/")) {
            gitHubWorkspaceService.evictSlug(updated.githubRepoUrl().substring("https://github.com/".length()));
        }
        return ResponseEntity.ok(updated);
    }
}
