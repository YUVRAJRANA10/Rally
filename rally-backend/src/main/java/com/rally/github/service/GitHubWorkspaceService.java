package com.rally.github.service;

import com.rally.github.dto.GitHubRepoOverviewResponse;
import com.rally.github.dto.GitHubRepoOverviewResponse.GitHubIssueItem;
import com.rally.github.dto.GitHubRepoOverviewResponse.GitHubPullRequestItem;
import com.rally.rally.service.RallyQueryService;
import com.rally.task.domain.Task;
import com.rally.task.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GitHubWorkspaceService {

    private static final int MAX_REMOTE_STATE_CHECKS_PER_REFRESH = 15;

    private final RallyQueryService rallyQueryService;
    private final GitHubApiClient gitHubApiClient;
    private final GitHubConfigProperties config;
    private final TaskRepository taskRepository;
    private final Map<String, CachedOverview> cache = new ConcurrentHashMap<>();

    public GitHubWorkspaceService(
            RallyQueryService rallyQueryService,
            GitHubApiClient gitHubApiClient,
            GitHubConfigProperties config,
            TaskRepository taskRepository) {
        this.rallyQueryService = rallyQueryService;
        this.gitHubApiClient = gitHubApiClient;
        this.config = config;
        this.taskRepository = taskRepository;
    }

    public GitHubRepoOverviewResponse getRepositoryOverview(UUID rallyId, boolean forceRefresh) {
        String repoSlug = rallyQueryService.getGithubRepoSlug(rallyId);
        if (!StringUtils.hasText(repoSlug)) {
            return GitHubRepoOverviewResponse.unlinked(config.isTokenConfigured());
        }

        Instant now = Instant.now();
        if (!forceRefresh) {
            CachedOverview cached = cache.get(repoSlug);
            if (cached != null && now.isBefore(cached.expiresAt())) {
                return cached.overview();
            }
        }

        GitHubRepoOverviewResponse fetched = gitHubApiClient.fetchRepositoryOverview(repoSlug);
        if (fetched.accessible()) {
            cache.put(repoSlug, new CachedOverview(fetched, now.plusSeconds(config.getCacheTtlSeconds())));
            syncLinkedTaskStates(rallyId, repoSlug, fetched, forceRefresh);
        }
        return fetched;
    }

    public void evictSlug(String repoSlug) {
        if (StringUtils.hasText(repoSlug)) {
            cache.remove(repoSlug);
        }
    }

    private void syncLinkedTaskStates(
            UUID rallyId,
            String repoSlug,
            GitHubRepoOverviewResponse overview,
            boolean forceRefresh) {
        List<Task> linkedTasks = taskRepository.findAllByRallyIdAndGithubRepoIgnoreCase(rallyId, repoSlug);
        if (linkedTasks.isEmpty()) {
            return;
        }

        Set<Integer> openIssueNumbers = new HashSet<>();
        if (overview.openIssues() != null) {
            for (GitHubIssueItem issue : overview.openIssues()) {
                openIssueNumbers.add(issue.number());
            }
        }
        Set<Integer> openPrNumbers = new HashSet<>();
        if (overview.openPullRequests() != null) {
            for (GitHubPullRequestItem pr : overview.openPullRequests()) {
                openPrNumbers.add(pr.number());
            }
        }

        List<Task> dirty = new ArrayList<>();
        int remoteChecksRemaining = MAX_REMOTE_STATE_CHECKS_PER_REFRESH;

        for (Task task : linkedTasks) {
            Integer number = task.getGithubIssueNumber() != null
                    ? task.getGithubIssueNumber()
                    : task.getGithubPrNumber();
            if (number == null || number <= 0) {
                continue;
            }

            boolean isPr = task.getGithubPrNumber() != null;
            String currentState = task.getGithubState() != null
                    ? task.getGithubState().toLowerCase(Locale.ROOT)
                    : "open";
            String resolvedState = null;

            if (!isPr && openIssueNumbers.contains(number)) {
                resolvedState = "open";
            } else if (isPr && openPrNumbers.contains(number)) {
                resolvedState = "open";
            } else if ((forceRefresh || "open".equals(currentState)) && remoteChecksRemaining > 0) {
                remoteChecksRemaining--;
                Optional<String> remote = gitHubApiClient.fetchIssueOrPullState(repoSlug, number);
                if (remote.isPresent()) {
                    resolvedState = remote.get();
                }
            }

            if (resolvedState != null && !resolvedState.equalsIgnoreCase(currentState)) {
                task.setGithubState(resolvedState);
                dirty.add(task);
            }
        }

        if (!dirty.isEmpty()) {
            taskRepository.saveAll(dirty);
        }
    }

    private record CachedOverview(GitHubRepoOverviewResponse overview, Instant expiresAt) {
    }
}
