package com.rally.meeting.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Locale;

@Component
public class LiveKitConfigProperties {

    private static final int MIN_TTL_SECONDS = 60;
    private static final int MAX_TTL_SECONDS = 3600;
    private static final int MIN_EMPTY_TIMEOUT_SECONDS = 60;

    private final String clientWsUrl;
    private final String serverHttpUrl;
    private final String apiKey;
    private final String apiSecret;
    private final int tokenTtlSeconds;
    private final int emptyTimeoutSeconds;

    public LiveKitConfigProperties(
            @Value("${rally.livekit.url:}") String rawUrl,
            @Value("${rally.livekit.api-key:}") String apiKey,
            @Value("${rally.livekit.api-secret:}") String apiSecret,
            @Value("${rally.livekit.token-ttl-seconds:3600}") int tokenTtlSeconds,
            @Value("${rally.livekit.empty-timeout-seconds:300}") int emptyTimeoutSeconds) {
        String normalizedBase = normalizeBaseUrl(rawUrl);
        this.clientWsUrl = toWsUrl(normalizedBase);
        this.serverHttpUrl = toHttpUrl(normalizedBase);
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.apiSecret = apiSecret != null ? apiSecret.trim() : "";
        this.tokenTtlSeconds = Math.max(MIN_TTL_SECONDS, Math.min(tokenTtlSeconds, MAX_TTL_SECONDS));
        this.emptyTimeoutSeconds = Math.max(MIN_EMPTY_TIMEOUT_SECONDS, emptyTimeoutSeconds);
    }

    public boolean isConfigured() {
        return StringUtils.hasText(clientWsUrl)
                && StringUtils.hasText(serverHttpUrl)
                && StringUtils.hasText(apiKey)
                && StringUtils.hasText(apiSecret);
    }

    public String getClientWsUrl() {
        return clientWsUrl;
    }

    public String getServerHttpUrl() {
        return serverHttpUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getApiSecret() {
        return apiSecret;
    }

    public int getTokenTtlSeconds() {
        return tokenTtlSeconds;
    }

    public int getEmptyTimeoutSeconds() {
        return emptyTimeoutSeconds;
    }

    private String normalizeBaseUrl(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            return "";
        }
        String trimmed = rawUrl.trim().replaceAll("/+$", "");
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("rally.livekit.url must be a valid URL", ex);
        }
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
        if (!("ws".equals(scheme) || "wss".equals(scheme) || "http".equals(scheme) || "https".equals(scheme))
                || !StringUtils.hasText(uri.getHost())) {
            throw new IllegalStateException("rally.livekit.url must use ws/wss/http/https with a host");
        }
        return trimmed;
    }

    private String toWsUrl(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        if (url.regionMatches(true, 0, "https://", 0, 8)) {
            return "wss://" + url.substring(8);
        }
        if (url.regionMatches(true, 0, "http://", 0, 7)) {
            return "ws://" + url.substring(7);
        }
        return url;
    }

    private String toHttpUrl(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        if (url.regionMatches(true, 0, "wss://", 0, 6)) {
            return "https://" + url.substring(6);
        }
        if (url.regionMatches(true, 0, "ws://", 0, 5)) {
            return "http://" + url.substring(5);
        }
        return url;
    }
}
