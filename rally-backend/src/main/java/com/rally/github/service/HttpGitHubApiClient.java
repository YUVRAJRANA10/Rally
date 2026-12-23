package com.rally.github.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.github.dto.GitHubRepoOverviewResponse;
import com.rally.github.dto.GitHubRepoOverviewResponse.GitHubCommitItem;
import com.rally.github.dto.GitHubRepoOverviewResponse.GitHubIssueItem;
import com.rally.github.dto.GitHubRepoOverviewResponse.GitHubPullRequestItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
public class HttpGitHubApiClient implements GitHubApiClient {

    private static final Logger log = LoggerFactory.getLogger(HttpGitHubApiClient.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);

    private final GitHubConfigProperties config;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpGitHubApiClient(GitHubConfigProperties config, ObjectMapper objectMapper) {
        this.config = config;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public GitHubRepoOverviewResponse fetchRepositoryOverview(String repoSlug) {
        String repoUrl = "https://github.com/" + repoSlug;
        try {
            HttpResponse<String> repoRes = sendGet("/repos/" + repoSlug);
            int status = repoRes.statusCode();
            if (status == 404) {
                return GitHubRepoOverviewResponse.unavailable(
                        repoSlug,
                        repoUrl,
                        config.isTokenConfigured(),
                        "Repository not found or is private. Public repositories sync automatically; link a public repo or configure GITHUB_API_TOKEN for repo access."
                );
            }
            if (status == 403 || status == 429) {
                return GitHubRepoOverviewResponse.unavailable(
                        repoSlug,
                        repoUrl,
                        config.isTokenConfigured(),
                        "GitHub API rate limit reached temporarily. Configure GITHUB_API_TOKEN for higher limits or try refreshing shortly."
                );
            }
            if (status < 200 || status >= 300) {
                return GitHubRepoOverviewResponse.unavailable(
                        repoSlug,
                        repoUrl,
                        config.isTokenConfigured(),
                        "GitHub returned HTTP " + status + " while reading repository details."
                );
            }

            JsonNode repoNode = objectMapper.readTree(repoRes.body());
            String fullName = repoNode.path("full_name").asText(repoSlug);
            String description = nullableText(repoNode.get("description"));
            String htmlUrl = repoNode.path("html_url").asText(repoUrl);
            String defaultBranch = nullableText(repoNode.get("default_branch"));
            int stars = repoNode.path("stargazers_count").asInt(0);
            int forks = repoNode.path("forks_count").asInt(0);
            int openIssuesCount = repoNode.path("open_issues_count").asInt(0);
            boolean isPrivate = repoNode.path("private").asBoolean(false);
            String primaryLanguage = nullableText(repoNode.get("language"));
            Instant pushedAt = parseInstant(nullableText(repoNode.get("pushed_at")));

            Map<String, Long> languages = fetchLanguages(repoSlug);
            List<GitHubCommitItem> commits = fetchCommits(repoSlug);
            List<GitHubPullRequestItem> pulls = fetchPullRequests(repoSlug);
            List<GitHubIssueItem> issues = fetchIssues(repoSlug);

            return new GitHubRepoOverviewResponse(
                    true,
                    repoSlug,
                    repoUrl,
                    config.isTokenConfigured(),
                    true,
                    null,
                    fullName,
                    description,
                    htmlUrl,
                    defaultBranch,
                    stars,
                    forks,
                    openIssuesCount,
                    isPrivate,
                    primaryLanguage,
                    languages,
                    pushedAt,
                    commits,
                    pulls,
                    issues
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return GitHubRepoOverviewResponse.unavailable(
                    repoSlug, repoUrl, config.isTokenConfigured(), "Interrupted while contacting GitHub.");
        } catch (Exception ex) {
            log.debug("GitHub fetch failed for {}: {}", repoSlug, ex.getMessage());
            return GitHubRepoOverviewResponse.unavailable(
                    repoSlug, repoUrl, config.isTokenConfigured(), "Unable to reach GitHub right now.");
        }
    }

    private Map<String, Long> fetchLanguages(String repoSlug) {
        try {
            HttpResponse<String> res = sendGet("/repos/" + repoSlug + "/languages");
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                return Map.of();
            }
            JsonNode root = objectMapper.readTree(res.body());
            Map<String, Long> map = new LinkedHashMap<>();
            var fields = root.fields();
            while (fields.hasNext() && map.size() < 6) {
                var entry = fields.next();
                map.put(entry.getKey(), entry.getValue().asLong(0));
            }
            return map;
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private List<GitHubCommitItem> fetchCommits(String repoSlug) {
        try {
            HttpResponse<String> res = sendGet("/repos/" + repoSlug + "/commits?per_page=8");
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                return List.of();
            }
            JsonNode arr = objectMapper.readTree(res.body());
            if (!arr.isArray()) {
                return List.of();
            }
            List<GitHubCommitItem> items = new ArrayList<>();
            for (JsonNode node : arr) {
                String sha = node.path("sha").asText("");
                if (!StringUtils.hasText(sha)) continue;
                String shortSha = sha.length() >= 7 ? sha.substring(0, 7) : sha;
                JsonNode commit = node.path("commit");
                String rawMsg = commit.path("message").asText("Commit");
                String headline = rawMsg.split("\\R", 2)[0].trim();
                if (headline.length() > 160) {
                    headline = headline.substring(0, 157) + "...";
                }
                String authorName = commit.path("author").path("name").asText(
                        node.path("author").path("login").asText("Unknown")
                );
                String avatarUrl = nullableText(node.path("author").get("avatar_url"));
                Instant committedAt = parseInstant(nullableText(commit.path("author").get("date")));
                String htmlUrl = node.path("html_url").asText("https://github.com/" + repoSlug + "/commit/" + sha);
                items.add(new GitHubCommitItem(sha, shortSha, headline, authorName, avatarUrl, committedAt, htmlUrl));
            }
            return items;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<GitHubPullRequestItem> fetchPullRequests(String repoSlug) {
        try {
            HttpResponse<String> res = sendGet("/repos/" + repoSlug + "/pulls?state=open&per_page=8");
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                return List.of();
            }
            JsonNode arr = objectMapper.readTree(res.body());
            if (!arr.isArray()) {
                return List.of();
            }
            List<GitHubPullRequestItem> items = new ArrayList<>();
            for (JsonNode node : arr) {
                items.add(new GitHubPullRequestItem(
                        node.path("number").asInt(0),
                        node.path("title").asText("Pull Request"),
                        node.path("state").asText("open"),
                        node.path("draft").asBoolean(false),
                        node.path("user").path("login").asText("unknown"),
                        nullableText(node.path("user").get("avatar_url")),
                        parseInstant(nullableText(node.get("created_at"))),
                        node.path("html_url").asText("https://github.com/" + repoSlug + "/pulls")
                ));
            }
            return items;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<GitHubIssueItem> fetchIssues(String repoSlug) {
        try {
            HttpResponse<String> res = sendGet("/repos/" + repoSlug + "/issues?state=open&per_page=15");
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                return List.of();
            }
            JsonNode arr = objectMapper.readTree(res.body());
            if (!arr.isArray()) {
                return List.of();
            }
            List<GitHubIssueItem> items = new ArrayList<>();
            for (JsonNode node : arr) {
                if (node.hasNonNull("pull_request")) {
                    continue;
                }
                List<String> labels = new ArrayList<>();
                JsonNode labelsNode = node.path("labels");
                if (labelsNode.isArray()) {
                    for (JsonNode label : labelsNode) {
                        String name = nullableText(label.get("name"));
                        if (name != null) labels.add(name);
                    }
                }
                items.add(new GitHubIssueItem(
                        node.path("number").asInt(0),
                        node.path("title").asText("Issue"),
                        node.path("state").asText("open"),
                        labels,
                        node.path("user").path("login").asText("unknown"),
                        parseInstant(nullableText(node.get("created_at"))),
                        node.path("html_url").asText("https://github.com/" + repoSlug + "/issues")
                ));
                if (items.size() >= 10) {
                    break;
                }
            }
            return items;
        } catch (Exception ex) {
            return List.of();
        }
    }

    @Override
    public Optional<String> fetchIssueOrPullState(String repoSlug, int number) {
        if (!StringUtils.hasText(repoSlug) || number <= 0) {
            return Optional.empty();
        }
        try {
            HttpResponse<String> res = sendGet("/repos/" + repoSlug + "/issues/" + number);
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                return Optional.empty();
            }
            JsonNode node = objectMapper.readTree(res.body());
            String state = nullableText(node.get("state"));
            if ("closed".equalsIgnoreCase(state) && node.hasNonNull("pull_request")) {
                HttpResponse<String> prRes = sendGet("/repos/" + repoSlug + "/pulls/" + number);
                if (prRes.statusCode() >= 200 && prRes.statusCode() < 300) {
                    JsonNode prNode = objectMapper.readTree(prRes.body());
                    if (prNode.hasNonNull("merged_at")) {
                        return Optional.of("merged");
                    }
                }
            }
            return StringUtils.hasText(state)
                    ? Optional.of(state.toLowerCase(Locale.ROOT))
                    : Optional.empty();
        } catch (Exception ex) {
            log.debug("Could not refresh GitHub state for {}#{}: {}", repoSlug, number, ex.getMessage());
            return Optional.empty();
        }
    }

    private HttpResponse<String> sendGet(String pathAndQuery) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(config.getApiBaseUrl() + pathAndQuery))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Rally-Workspace")
                .GET();
        if (config.isTokenConfigured()) {
            builder.header("Authorization", "Bearer " + config.getToken());
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String nullableText(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String text = node.asText("");
        return StringUtils.hasText(text) ? text.trim() : null;
    }

    private Instant parseInstant(String iso) {
        if (!StringUtils.hasText(iso)) {
            return null;
        }
        try {
            return Instant.parse(iso);
        } catch (Exception ex) {
            return null;
        }
    }
}
