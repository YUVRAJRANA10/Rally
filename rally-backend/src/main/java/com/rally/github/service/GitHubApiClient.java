package com.rally.github.service;

import com.rally.github.dto.GitHubRepoOverviewResponse;

public interface GitHubApiClient {

    GitHubRepoOverviewResponse fetchRepositoryOverview(String repoSlug);
}
