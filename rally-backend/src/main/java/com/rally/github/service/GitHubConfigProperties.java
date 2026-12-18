package com.rally.github.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class GitHubConfigProperties {

    private static final long MIN_CACHE_TTL_SECONDS = 30L;
    private static final long MAX_CACHE_TTL_SECONDS = 900L;

    private final String token;
    private final String apiBaseUrl;
    private final long cacheTtlSeconds;

    public GitHubConfigProperties(
            @Value("${rally.github.token:}") String token,
            @Value("${rally.github.api-base-url:https://api.github.com}") String apiBaseUrl,
            @Value("${rally.github.cache-ttl-seconds:180}") long cacheTtlSeconds) {
        this.token = token != null ? token.trim() : "";
        this.apiBaseUrl = normalizeBaseUrl(apiBaseUrl);
        this.cacheTtlSeconds = Math.max(MIN_CACHE_TTL_SECONDS, Math.min(cacheTtlSeconds, MAX_CACHE_TTL_SECONDS));
    }

    public boolean isTokenConfigured() {
        return StringUtils.hasText(token);
    }

    public String getToken() {
        return token;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public long getCacheTtlSeconds() {
        return cacheTtlSeconds;
    }

    private String normalizeBaseUrl(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "https://api.github.com";
        }
        return raw.trim().replaceAll("/+$", "");
    }
}
