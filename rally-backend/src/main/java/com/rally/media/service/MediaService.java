package com.rally.media.service;

import com.rally.media.domain.MediaPurpose;
import com.rally.media.dto.UploadSignatureResponse;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    static final String ALLOWED_IMAGE_FORMATS = "jpg,jpeg,png,webp,gif";
    private static final long MAX_PROXY_DOWNLOAD_BYTES = 10_485_760L; // 10 MB
    private static final Pattern CLOUDINARY_DELIVERY_PATH =
            Pattern.compile("^(image|raw)/(upload|authenticated|private)/(?:s--[^/]+--/)?(?:v\\d+/)?(.+)$");

    @FunctionalInterface
    public interface RemoteAssetFetcher {
        FetchedAsset fetch(String signedUrl) throws IOException, InterruptedException;
    }

    public record FetchedAsset(int statusCode, byte[] body, String cldError) {
    }

    public record CloudinaryAssetRef(
            String publicId,
            String resourceType,
            String deliveryType,
            String format,
            String filename
    ) {
    }

    private final CloudinaryConfigProperties config;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final RemoteAssetFetcher remoteAssetFetcher;

    @Autowired
    public MediaService(
            CloudinaryConfigProperties config,
            RallyAuthorizationService rallyAuthorizationService) {
        this(config, rallyAuthorizationService, defaultHttpFetcher());
    }

    public MediaService(
            CloudinaryConfigProperties config,
            RallyAuthorizationService rallyAuthorizationService,
            RemoteAssetFetcher remoteAssetFetcher) {
        this.config = config;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.remoteAssetFetcher = remoteAssetFetcher;
    }

    private static RemoteAssetFetcher defaultHttpFetcher() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return signedUrl -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create(signedUrl))
                    .timeout(Duration.ofSeconds(25))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            String cldError = response.headers().firstValue("X-Cld-Error").orElse(null);
            return new FetchedAsset(response.statusCode(), response.body(), cldError);
        };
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
        boolean isPrivateWorkspaceAsset =
                purpose == MediaPurpose.WORKSPACE_FILE || purpose == MediaPurpose.WORKSPACE_RESOURCE;
        String deliveryType = isPrivateWorkspaceAsset ? "authenticated" : null;

        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("folder", folder);
        paramsToSign.put("timestamp", String.valueOf(timestamp));

        if (deliveryType != null) {
            paramsToSign.put("type", deliveryType);
        }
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
                isRawFile,
                deliveryType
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

    public boolean isValidWorkspaceResourcePublicId(UUID rallyId, String publicId) {
        if (rallyId == null || !StringUtils.hasText(publicId)) {
            return false;
        }
        String trimmed = publicId.trim();
        if (trimmed.contains("..") || trimmed.contains("\\") || trimmed.chars().anyMatch(ch -> ch < 32)) {
            return false;
        }
        String expectedPrefix = "rally/resources/" + rallyId + "/";
        return trimmed.startsWith(expectedPrefix) && trimmed.length() > expectedPrefix.length();
    }

    public CloudinaryAssetRef parseConfiguredCloudinaryUrl(String rawUrl) {
        if (!config.isConfigured() || !StringUtils.hasText(rawUrl)) {
            return null;
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!"res.cloudinary.com".equalsIgnoreCase(uri.getHost()) || uri.getRawPath() == null) {
                return null;
            }
            String cloudPrefix = "/" + config.getCloudName() + "/";
            String rawPath = uri.getRawPath();
            if (!rawPath.startsWith(cloudPrefix)) {
                return null;
            }
            String remainder = rawPath.substring(cloudPrefix.length());
            Matcher matcher = CLOUDINARY_DELIVERY_PATH.matcher(remainder);
            if (!matcher.matches()) {
                return null;
            }
            String resourceType = matcher.group(1);
            String deliveryType = matcher.group(2);
            String encodedId = matcher.group(3);
            String decodedId = URLDecoder.decode(encodedId, StandardCharsets.UTF_8);

            String publicId = decodedId;
            String format = null;
            int lastSlash = decodedId.lastIndexOf('/');
            String tail = lastSlash >= 0 ? decodedId.substring(lastSlash + 1) : decodedId;
            String filename = sanitizeFilename(tail, "resource-file");

            if ("image".equals(resourceType)) {
                int dotIdx = tail.lastIndexOf('.');
                if (dotIdx > 0 && dotIdx < tail.length() - 1) {
                    format = tail.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
                    publicId = (lastSlash >= 0 ? decodedId.substring(0, lastSlash + 1) : "")
                            + tail.substring(0, dotIdx);
                }
            }

            return new CloudinaryAssetRef(publicId, resourceType, deliveryType, format, filename);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public byte[] fetchPrivateResourceBytes(CloudinaryAssetRef assetRef) {
        if (!config.isConfigured()) {
            throw new ServiceUnavailableException("Media storage is not configured on this server");
        }
        String signedUrl = buildPrivateDownloadUrl(
                assetRef.publicId(),
                assetRef.resourceType(),
                assetRef.deliveryType(),
                assetRef.format(),
                Instant.now()
        );
        try {
            FetchedAsset fetched = remoteAssetFetcher.fetch(signedUrl);
            int status = fetched.statusCode();
            if (status >= 200 && status < 300) {
                byte[] body = fetched.body() != null ? fetched.body() : new byte[0];
                if (body.length > MAX_PROXY_DOWNLOAD_BYTES) {
                    throw new ServiceUnavailableException("Uploaded file exceeds maximum proxy download size");
                }
                return body;
            }
            log.warn("Cloudinary private download failed status={} cldError={}", status, fetched.cldError());
            if (status == 404) {
                throw new NotFoundException("Uploaded file could not be found in media storage");
            }
            if (status == 401 || status == 403) {
                String cldError = fetched.cldError() != null ? fetched.cldError().toLowerCase(Locale.ROOT) : "";
                if (cldError.contains("pdf") || cldError.contains("zip") || cldError.contains("deny")) {
                    throw new ServiceUnavailableException(
                            "File delivery is restricted by the Cloudinary account policy. "
                                    + "Enable 'Allow delivery of PDF and ZIP files' under Cloudinary Settings -> Security.");
                }
                throw new ServiceUnavailableException(
                        "Unable to authorize download from media storage right now.");
            }
            throw new ServiceUnavailableException("Unable to retrieve the uploaded file right now. Please try again.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("File download was interrupted");
        } catch (IOException ex) {
            log.warn("Cloudinary private download I/O error: {}", ex.getMessage());
            throw new ServiceUnavailableException("Unable to connect to media storage for download");
        }
    }

    public String buildPrivateDownloadUrl(
            String publicId,
            String resourceType,
            String deliveryType,
            String format,
            Instant now) {
        String safeResourceType = "image".equalsIgnoreCase(resourceType) ? "image" : "raw";
        String safeDeliveryType = StringUtils.hasText(deliveryType)
                ? deliveryType.trim().toLowerCase(Locale.ROOT)
                : "authenticated";
        long timestamp = now.getEpochSecond();
        long expiresAt = now.plusSeconds(300).getEpochSecond();

        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("attachment", "true");
        paramsToSign.put("expires_at", String.valueOf(expiresAt));
        if (StringUtils.hasText(format)
                && ("image".equals(safeResourceType)
                || !publicId.toLowerCase(Locale.ROOT).endsWith("." + format.trim().toLowerCase(Locale.ROOT)))) {
            paramsToSign.put("format", format.trim().toLowerCase(Locale.ROOT));
        }
        paramsToSign.put("public_id", publicId);
        paramsToSign.put("timestamp", String.valueOf(timestamp));
        paramsToSign.put("type", safeDeliveryType);

        String signature = signCloudinaryParams(paramsToSign, config.getApiSecret());

        Map<String, String> queryParams = new TreeMap<>(paramsToSign);
        queryParams.put("api_key", config.getApiKey());
        queryParams.put("signature", signature);

        String query = queryParams.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                        + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));

        return "https://api.cloudinary.com/v1_1/"
                + URLEncoder.encode(config.getCloudName(), StandardCharsets.UTF_8)
                + "/" + safeResourceType + "/download?" + query;
    }

    public static String sanitizeFilename(String candidate, String fallback) {
        String base = StringUtils.hasText(candidate) ? candidate.trim() : "";
        base = base.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        base = base.replaceAll("[\\r\\n\\t\\p{Cntrl}\"/\\\\<>:|?*]", "_").trim();
        while (base.startsWith(".")) {
            base = base.substring(1);
        }
        if (!StringUtils.hasText(base)) {
            String safeFallback = StringUtils.hasText(fallback)
                    ? fallback.trim().replaceAll("[^A-Za-z0-9._-]", "_")
                    : "rally-file";
            return StringUtils.hasText(safeFallback) ? safeFallback : "rally-file";
        }
        return base.length() > 180 ? base.substring(0, 180) : base;
    }
}
