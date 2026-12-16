package com.rally.workspace.service;

import com.rally.membership.service.RallyAuthorizationService;
import com.rally.profile.service.ProfileService;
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

    public ResourceService(
            ResourceRepository resourceRepository,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            ActivityService activityService) {
        this.resourceRepository = resourceRepository;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.activityService = activityService;
    }

    @Transactional(readOnly = true)
    public List<ResourceResponse> listResources(UUID rallyId) {
        List<Resource> resources = resourceRepository.findAllByRallyIdOrderByCreatedAtDesc(rallyId);
        if (resources.isEmpty()) {
            return List.of();
        }
        Set<UUID> userIds = resources.stream().map(Resource::getAddedBy).collect(Collectors.toSet());
        Map<UUID, String> displayNames = profileService.getDisplayNamesByUserIds(userIds);

        return resources.stream()
                .map(r -> toResponse(r, displayNames.getOrDefault(r.getAddedBy(), "Unknown")))
                .toList();
    }

    @Transactional
    public ResourceResponse addResource(UUID rallyId, UUID addedBy, CreateResourceRequest request) {
        String trimmedTitle = request.title().trim();
        String validatedUrl = validateHttpUrl(request.url().trim());
        String desc = StringUtils.hasText(request.description()) ? request.description().trim() : null;

        Resource saved = resourceRepository.saveAndFlush(
                new Resource(rallyId, addedBy, trimmedTitle, validatedUrl, desc));

        String actorName = profileService.getDisplayName(addedBy);
        activityService.recordEvent(
                rallyId,
                addedBy,
                "RESOURCE_ADDED",
                actorName + " added resource \"" + saved.getTitle() + "\"",
                Map.of("resourceId", saved.getId().toString(), "title", saved.getTitle())
        );

        return toResponse(saved, actorName);
    }

    @Transactional
    public void deleteResource(UUID rallyId, UUID resourceId, UUID currentUserId) {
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

    private ResourceResponse toResponse(Resource r, String displayName) {
        return new ResourceResponse(
                r.getId(),
                r.getRallyId(),
                r.getAddedBy(),
                displayName,
                r.getTitle(),
                r.getUrl(),
                r.getDescription(),
                r.getCreatedAt()
        );
    }
}
