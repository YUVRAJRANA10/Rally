package com.rally.media.service;

import com.rally.media.domain.MediaPurpose;
import com.rally.media.dto.UploadSignatureResponse;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.ServiceUnavailableException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MediaService {

    static final String ALLOWED_IMAGE_FORMATS = "jpg,jpeg,png,webp,gif";

    private final CloudinaryConfigProperties config;
    private final RallyAuthorizationService rallyAuthorizationService;

    public MediaService(
            CloudinaryConfigProperties config,
            RallyAuthorizationService rallyAuthorizationService) {
        this.config = config;
        this.rallyAuthorizationService = rallyAuthorizationService;
    }

    public UploadSignatureResponse createSignedUpload(
            UUID currentUserId,
            MediaPurpose purpose,
            UUID rallyId) {
        if (!config.isConfigured()) {
            throw new ServiceUnavailableException(
                    "File and image uploads are not configured on this server yet",
                    "MEDIA_UPLOAD_NOT_CONFIGURED"
            );
        }

        String folder = resolveAuthorizedFolder(currentUserId, purpose, rallyId);
        long timestamp = Instant.now().getEpochSecond();
        boolean isRawFile = purpose == MediaPurpose.WORKSPACE_FILE;

        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("folder", folder);
        paramsToSign.put("timestamp", String.valueOf(timestamp));

        if (isRawFile) {
            paramsToSign.put("use_filename", "true");
        } else {
            paramsToSign.put("allowed_formats", ALLOWED_IMAGE_FORMATS);
        }

        String signature = signCloudinaryParams(paramsToSign, config.getApiSecret());
        String resourceEndpoint = isRawFile ? "/raw/upload" : "/image/upload";
        String uploadUrl = "https://api.cloudinary.com/v1_1/" + config.getCloudName() + resourceEndpoint;

        return new UploadSignatureResponse(
                uploadUrl,
                config.getCloudName(),
                config.getApiKey(),
                timestamp,
                signature,
                folder,
                isRawFile ? "" : ALLOWED_IMAGE_FORMATS,
                config.getMaxFileSizeBytes(),
                isRawFile
        );
    }

    private String resolveAuthorizedFolder(UUID userId, MediaPurpose purpose, UUID rallyId) {
        return switch (purpose) {
            case AVATAR -> "rally/avatars/" + userId;
            case RALLY_LOGO, RALLY_MEDIA -> {
                if (rallyId == null) {
                    yield "rally/drafts/" + userId;
                }
                if (!rallyAuthorizationService.isOwner(rallyId, userId)) {
                    throw new ForbiddenException("Only the rally owner can upload rally branding or showcase media");
                }
                yield "rally/rallies/" + rallyId;
            }
            case WORKSPACE_RESOURCE, WORKSPACE_FILE -> {
                if (rallyId == null) {
                    throw new BadRequestException("Rally ID is required to upload workspace resources");
                }
                if (!rallyAuthorizationService.isActiveMember(rallyId, userId)) {
                    throw new ForbiddenException("Only active rally members can upload workspace resources");
                }
                yield "rally/resources/" + rallyId;
            }
        };
    }

    static String signCloudinaryParams(Map<String, String> params, String apiSecret) {
        Map<String, String> sorted = new TreeMap<>(params);
        String payload = sorted.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("&")) + apiSecret;
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] digest = sha1.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-1 algorithm unavailable", ex);
        }
    }
}
