package com.rally.workspace.service;

import com.rally.media.service.MediaService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.workspace.domain.Resource;
import com.rally.workspace.dto.CreateResourceRequest;
import com.rally.workspace.dto.ResourceResponse;
import com.rally.workspace.repository.ResourceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ResourceService {

    private final ResourceRepository resourceRepository;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final ProfileService profileService;
    private final ActivityService activityService;
    private final RallyQueryService rallyQueryService;
    private final MediaService mediaService;

    public ResourceService(
            ResourceRepository resourceRepository,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            ActivityService activityService,
            RallyQueryService rallyQueryService,
            MediaService mediaService) {
        this.resourceRepository = resourceRepository;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.activityService = activityService;
        this.rallyQueryService = rallyQueryService;
        this.mediaService = mediaService;
    }

    @Transactional(readOnly = true)
    public List<ResourceResponse> listResources(UUID rallyId) {
        List<Resource> resources = resourceRepository.findAllByRallyIdOrderByCreatedAtDesc(rallyId);
        if (resources.isEmpty()) {
            return List.of();
        }
        Set<UUID> userIds = resources.stream().map(Resource::getAddedBy).collect(Collectors.toSet());
        var identities = profileService.getIdentitySummariesByUserIds(userIds);

        return resources.stream()
                .map(r -> {
                    var author = identities.get(r.getAddedBy());
                    return toResponse(
                            r,
                            author != null ? author.displayName() : "Unknown",
                            author != null ? author.username() : null,
                            author != null ? author.avatarUrl() : null
                    );
                })
                .toList();
    }

    @Transactional
    public ResourceResponse addResource(UUID rallyId, UUID addedBy, CreateResourceRequest request) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        String trimmedTitle = request.title().trim();
        String desc = StringUtils.hasText(request.description()) ? request.description().trim() : null;

        Resource toSave;
        if (StringUtils.hasText(request.filePublicId())) {
            String publicId = request.filePublicId().trim();
            if (!mediaService.isValidWorkspaceResourcePublicId(rallyId, publicId)) {
                throw new BadRequestException("Invalid uploaded workspace file reference");
            }
            if (request.fileSizeBytes() != null && request.fileSizeBytes() < 0) {
                throw new BadRequestException("File size must be non-negative");
            }
            String resourceType = "image".equalsIgnoreCase(request.fileResourceType()) ? "image" : "raw";
            String tail = publicId.substring(publicId.lastIndexOf('/') + 1);
            String defaultName = tail;
            if ("image".equals(resourceType) && StringUtils.hasText(request.fileFormat()) && !tail.contains(".")) {
                defaultName = tail + "." + request.fileFormat().trim().toLowerCase(java.util.Locale.ROOT);
            }
            String safeFilename = MediaService.sanitizeFilename(request.originalFilename(), defaultName);
            toSave = new Resource(rallyId, addedBy, trimmedTitle, "rally-file://" + safeFilename, desc);
            toSave.attachStoredFile(
                    "CLOUDINARY",
                    publicId,
                    resourceType,
                    "authenticated",
                    safeFilename,
                    request.fileSizeBytes()
            );
        } else {
            if (!StringUtils.hasText(request.url())) {
                throw new BadRequestException("Provide either a resource URL or an uploaded workspace file");
            }
            String validatedUrl = validateHttpUrl(request.url().trim());
            toSave = new Resource(rallyId, addedBy, trimmedTitle, validatedUrl, desc);
            MediaService.CloudinaryAssetRef parsed = mediaService.parseConfiguredCloudinaryUrl(validatedUrl);
            if (parsed != null) {
                String safeFilename = MediaService.sanitizeFilename(parsed.filename(), trimmedTitle);
                toSave = new Resource(rallyId, addedBy, trimmedTitle, "rally-file://" + safeFilename, desc);
                toSave.attachStoredFile(
                        "CLOUDINARY",
                        parsed.publicId(),
                        parsed.resourceType(),
                        parsed.deliveryType(),
                        safeFilename,
                        null
                );
            }
        }

        Resource saved = resourceRepository.saveAndFlush(toSave);

        var actor = profileService.getIdentitySummary(addedBy);
        activityService.recordEvent(
                rallyId,
                addedBy,
                "RESOURCE_ADDED",
                actor.displayName() + " added resource \"" + saved.getTitle() + "\"",
                Map.of("resourceId", saved.getId().toString(), "title", saved.getTitle())
        );

        return toResponse(saved, actor.displayName(), actor.username(), actor.avatarUrl());
    }

    @Transactional(readOnly = true)
    public DownloadedResourceFile downloadResourceFile(UUID rallyId, UUID resourceId) {
        Resource resource = resourceRepository.findByIdAndRallyId(resourceId, rallyId)
                .orElseThrow(() -> new NotFoundException("Resource not found: " + resourceId));

        MediaService.CloudinaryAssetRef assetRef = resolveAssetRef(resource);
        if (assetRef == null) {
            throw new BadRequestException("This resource is an external web link and not a downloadable file");
        }

        byte[] bytes = mediaService.fetchPrivateResourceBytes(assetRef);
        String filename = MediaService.sanitizeFilename(
                assetRef.filename(),
                MediaService.sanitizeFilename(resource.getTitle(), "rally-resource")
        );
        return new DownloadedResourceFile(filename, bytes);
    }

    public record DownloadedResourceFile(String filename, byte[] bytes) {
    }

    @Transactional
    public void deleteResource(UUID rallyId, UUID resourceId, UUID currentUserId) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        Resource resource = resourceRepository.findByIdAndRallyId(resourceId, rallyId)
                .orElseThrow(() -> new NotFoundException("Resource not found: " + resourceId));

        boolean isCreator = resource.getAddedBy().equals(currentUserId);
        if (!isCreator && !rallyAuthorizationService.isOwner(rallyId, currentUserId)) {
            throw new ForbiddenException("Only the resource creator or rally owner can delete this resource");
        }

        resourceRepository.delete(resource);
    }

    private String validateHttpUrl(String url) {
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || !StringUtils.hasText(uri.getHost())) {
                throw new BadRequestException("Resource URL must be a valid http or https URL");
            }
            return url;
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Resource URL must be a valid http or https URL");
        }
    }

    private ResourceResponse toResponse(
            Resource r,
            String displayName,
            String username,
            String avatarUrl) {
        MediaService.CloudinaryAssetRef assetRef = resolveAssetRef(r);
        boolean isFile = assetRef != null || (r.getUrl() != null && r.getUrl().startsWith("rally-file://"));
        String safeUrl = isFile ? null : r.getUrl();
        String fileName = isFile
                ? (StringUtils.hasText(r.getOriginalFilename())
                        ? r.getOriginalFilename()
                        : (assetRef != null ? assetRef.filename() : MediaService.sanitizeFilename(r.getTitle(), "file")))
                : null;
        String downloadPath = isFile
                ? "/api/v1/rallies/" + r.getRallyId() + "/resources/" + r.getId() + "/download"
                : null;

        return new ResourceResponse(
                r.getId(),
                r.getRallyId(),
                r.getAddedBy(),
                displayName,
                username,
                avatarUrl,
                r.getTitle(),
                safeUrl,
                r.getDescription(),
                r.getCreatedAt(),
                isFile,
                fileName,
                r.getFileSizeBytes(),
                downloadPath
        );
    }

    private MediaService.CloudinaryAssetRef resolveAssetRef(Resource r) {
        if (StringUtils.hasText(r.getStoragePublicId())) {
            String resourceType = "image".equalsIgnoreCase(r.getStorageResourceType()) ? "image" : "raw";
            String deliveryType = StringUtils.hasText(r.getStorageDeliveryType())
                    ? r.getStorageDeliveryType()
                    : "authenticated";
            String filename = StringUtils.hasText(r.getOriginalFilename())
                    ? r.getOriginalFilename()
                    : MediaService.sanitizeFilename(r.getTitle(), "file");
            String format = null;
            if ("image".equals(resourceType)) {
                int dot = filename.lastIndexOf('.');
                if (dot > 0 && dot < filename.length() - 1) {
                    format = filename.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
                }
            }
            return new MediaService.CloudinaryAssetRef(
                    r.getStoragePublicId(),
                    resourceType,
                    deliveryType,
                    format,
                    filename
            );
        }
        return mediaService.parseConfiguredCloudinaryUrl(r.getUrl());
    }
}
