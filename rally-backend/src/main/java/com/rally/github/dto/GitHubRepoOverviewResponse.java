package com.rally.github.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record GitHubRepoOverviewResponse(
        boolean linked,
        String repoSlug,
        String repoUrl,
        boolean tokenConfigured,
        boolean accessible,
        String errorMessage,
        String fullName,
        String description,
        String htmlUrl,
        String defaultBranch,
        int stars,
        int forks,
        int openIssuesCount,
        boolean isPrivate,
        String primaryLanguage,
        Map<String, Long> languages,
        Instant pushedAt,
        List<GitHubCommitItem> recentCommits,
        List<GitHubPullRequestItem> openPullRequests,
        List<GitHubIssueItem> openIssues
) {
    public static GitHubRepoOverviewResponse unlinked(boolean tokenConfigured) {
        return new GitHubRepoOverviewResponse(
                false, null, null, tokenConfigured, false, null,
                null, null, null, null, 0, 0, 0, false, null,
                Map.of(), null, List.of(), List.of(), List.of()
        );
    }

    public static GitHubRepoOverviewResponse unavailable(
            String repoSlug,
            String repoUrl,
            boolean tokenConfigured,
            String errorMessage) {
        return new GitHubRepoOverviewResponse(
                true, repoSlug, repoUrl, tokenConfigured, false, errorMessage,
                repoSlug, null, repoUrl, null, 0, 0, 0, false, null,
                Map.of(), null, List.of(), List.of(), List.of()
        );
    }

    public record GitHubCommitItem(
            String sha,
            String shortSha,
            String message,
            String authorName,
            String authorAvatarUrl,
            Instant committedAt,
            String htmlUrl
    ) {
    }

    public record GitHubPullRequestItem(
            int number,
            String title,
            String state,
            boolean draft,
            String authorLogin,
            String authorAvatarUrl,
            Instant createdAt,
            String htmlUrl
    ) {
    }

    public record GitHubIssueItem(
            int number,
            String title,
            String state,
            List<String> labels,
            String authorLogin,
            Instant createdAt,
            String htmlUrl
    ) {
    }
}
