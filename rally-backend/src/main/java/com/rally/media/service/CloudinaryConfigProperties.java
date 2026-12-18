package com.rally.media.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class CloudinaryConfigProperties {

    private static final long MIN_MAX_FILE_SIZE_BYTES = 262_144L; // 256 KB
    private static final long MAX_MAX_FILE_SIZE_BYTES = 10_485_760L; // 10 MB

    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final long maxFileSizeBytes;

    public CloudinaryConfigProperties(
            @Value("${rally.cloudinary.cloud-name:}") String cloudName,
            @Value("${rally.cloudinary.api-key:}") String apiKey,
            @Value("${rally.cloudinary.api-secret:}") String apiSecret,
            @Value("${rally.cloudinary.max-file-size-bytes:5242880}") long maxFileSizeBytes) {
        this.cloudName = cloudName != null ? cloudName.trim() : "";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.apiSecret = apiSecret != null ? apiSecret.trim() : "";
        this.maxFileSizeBytes = Math.max(MIN_MAX_FILE_SIZE_BYTES, Math.min(maxFileSizeBytes, MAX_MAX_FILE_SIZE_BYTES));
    }

    public boolean isConfigured() {
        return StringUtils.hasText(cloudName)
                && StringUtils.hasText(apiKey)
                && StringUtils.hasText(apiSecret);
    }

    public String getCloudName() {
        return cloudName;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getApiSecret() {
        return apiSecret;
    }

    public long getMaxFileSizeBytes() {
        return maxFileSizeBytes;
    }
}
