package com.rally.profile.service;

import com.rally.profile.domain.UserProfile;
import com.rally.profile.dto.BuilderSummaryResponse;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.repository.ProfileRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class BuilderSearchService {

    private static final int MIN_QUERY_LENGTH = 2;
    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 20;

    private final ProfileRepository profileRepository;
    private final ActiveUserLookup activeUserLookup;

    public BuilderSearchService(ProfileRepository profileRepository, ActiveUserLookup activeUserLookup) {
        this.profileRepository = profileRepository;
        this.activeUserLookup = activeUserLookup;
    }

    /**
     * Searches active builders (excluding the caller) by display name or exact email match
     * without returning user email addresses in the response payload.
     */
    @Transactional(readOnly = true)
    public List<BuilderSummaryResponse> searchBuilders(String rawQuery, UUID currentUserId, int requestedLimit) {
        if (!StringUtils.hasText(rawQuery)) {
            return List.of();
        }

        String trimmed = rawQuery.trim();
        if (trimmed.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }

        int safeLimit = requestedLimit > 0 ? Math.min(requestedLimit, MAX_LIMIT) : DEFAULT_LIMIT;
        Map<UUID, UserProfile> orderedResults = new LinkedHashMap<>();

        if (trimmed.contains("@")) {
            Optional<UUID> emailMatch = activeUserLookup.findActiveUserIdByEmail(trimmed.toLowerCase(Locale.ROOT));
            if (emailMatch.isPresent() && !emailMatch.get().equals(currentUserId)) {
                profileRepository.findWithSkillsByUserId(emailMatch.get())
                        .ifPresent(profile -> orderedResults.put(profile.getUserId(), profile));
            }
        }

        if (orderedResults.size() < safeLimit) {
            List<UserProfile> nameMatches = profileRepository
                    .findByUserIdNotAndDisplayNameContainingIgnoreCaseOrderByDisplayNameAsc(
                            currentUserId,
                            trimmed,
                            PageRequest.of(0, safeLimit)
                    );

            if (!nameMatches.isEmpty()) {
                List<UUID> candidateIds = nameMatches.stream()
                        .map(UserProfile::getUserId)
                        .filter(id -> !orderedResults.containsKey(id))
                        .toList();

                if (!candidateIds.isEmpty()) {
                    Set<UUID> activeIds = activeUserLookup.findActiveUserIdsIn(candidateIds);
                    if (!activeIds.isEmpty()) {
                        List<UserProfile> hydrated = profileRepository
                                .findAllWithSkillsByUserIdInOrderByDisplayNameAsc(activeIds);
                        for (UserProfile profile : hydrated) {
                            orderedResults.putIfAbsent(profile.getUserId(), profile);
                            if (orderedResults.size() >= safeLimit) {
                                break;
                            }
                        }
                    }
                }
            }
        }

        return orderedResults.values().stream()
                .limit(safeLimit)
                .map(this::toSummaryResponse)
                .toList();
    }

    private BuilderSummaryResponse toSummaryResponse(UserProfile profile) {
        List<SkillResponse> skills = profile.getSkills().stream()
                .map(skill -> new SkillResponse(skill.getId(), skill.getName()))
                .toList();

        return new BuilderSummaryResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getAvatarUrl(),
                profile.getAvailability(),
                skills
        );
    }
}
