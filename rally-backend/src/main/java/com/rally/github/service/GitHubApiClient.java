package com.rally.github.service;

import com.rally.github.dto.GitHubRepoOverviewResponse;

import java.util.Optional;

public interface GitHubApiClient {

    GitHubRepoOverviewResponse fetchRepositoryOverview(String repoSlug);

    default Optional<String> fetchIssueOrPullState(String repoSlug, int number) {
        return Optional.empty();
    }
}
