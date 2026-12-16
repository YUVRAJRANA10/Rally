package com.rally.workspace.service;

import com.rally.profile.service.ProfileService;
import com.rally.shared.pagination.PagedResponse;
import com.rally.workspace.domain.ActivityEvent;
import com.rally.workspace.dto.ActivityEventResponse;
import com.rally.workspace.repository.ActivityRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ActivityService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ActivityRepository activityRepository;
    private final ProfileService profileService;

    public ActivityService(ActivityRepository activityRepository, ProfileService profileService) {
        this.activityRepository = activityRepository;
        this.profileService = profileService;
    }

    @Transactional
    public void recordEvent(
            UUID rallyId,
            UUID actorId,
            String eventType,
            String summary,
            Map<String, Object> metadata) {
        activityRepository.save(new ActivityEvent(rallyId, actorId, eventType, summary, metadata));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ActivityEventResponse> getActivity(UUID rallyId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<ActivityEvent> eventPage = activityRepository.findAllByRallyIdOrderByCreatedAtDesc(rallyId, pageable);
        List<ActivityEvent> events = eventPage.getContent();

        Set<UUID> actorIds = new HashSet<>();
        for (ActivityEvent event : events) {
            if (event.getActorId() != null) {
                actorIds.add(event.getActorId());
            }
        }
        Map<UUID, String> displayNames = actorIds.isEmpty()
                ? Map.of()
                : profileService.getDisplayNamesByUserIds(actorIds);

        List<ActivityEventResponse> responses = events.stream()
                .map(e -> new ActivityEventResponse(
                        e.getId(),
                        e.getRallyId(),
                        e.getActorId(),
                        e.getActorId() != null ? displayNames.getOrDefault(e.getActorId(), "Unknown") : null,
                        e.getEventType(),
                        e.getSummary(),
                        e.getMetadata(),
                        e.getCreatedAt()
                ))
                .toList();

        return new PagedResponse<>(
                responses,
                eventPage.getNumber(),
                eventPage.getSize(),
                eventPage.getTotalElements(),
                eventPage.getTotalPages(),
                eventPage.isLast()
        );
    }
}
