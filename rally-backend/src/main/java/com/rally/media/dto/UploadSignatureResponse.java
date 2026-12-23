package com.rally.media.dto;

public record UploadSignatureResponse(
        String uploadUrl,
        String cloudName,
        String apiKey,
        long timestamp,
        String signature,
        String folder,
        String allowedFormats,
        long maxFileSizeBytes,
        boolean useFilename,
        String deliveryType
) {
    public UploadSignatureResponse(
            String uploadUrl,
            String cloudName,
            String apiKey,
            long timestamp,
            String signature,
            String folder,
            String allowedFormats,
            long maxFileSizeBytes,
            boolean useFilename) {
        this(uploadUrl, cloudName, apiKey, timestamp, signature, folder, allowedFormats, maxFileSizeBytes, useFilename, null);
    }
}
