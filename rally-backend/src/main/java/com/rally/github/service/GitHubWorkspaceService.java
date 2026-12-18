package com.rally.github.service;

import com.rally.github.dto.GitHubRepoOverviewResponse;
import com.rally.rally.service.RallyQueryService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GitHubWorkspaceService {

    private final RallyQueryService rallyQueryService;
    private final GitHubApiClient gitHubApiClient;
    private final GitHubConfigProperties config;
    private final Map<String, CachedOverview> cache = new ConcurrentHashMap<>();

    public GitHubWorkspaceService(
            RallyQueryService rallyQueryService,
            GitHubApiClient gitHubApiClient,
            GitHubConfigProperties config) {
        this.rallyQueryService = rallyQueryService;
        this.gitHubApiClient = gitHubApiClient;
        this.config = config;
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
        }
        return fetched;
    }

    public void evictSlug(String repoSlug) {
        if (StringUtils.hasText(repoSlug)) {
            cache.remove(repoSlug);
        }
    }

    private record CachedOverview(GitHubRepoOverviewResponse overview, Instant expiresAt) {
    }
}
