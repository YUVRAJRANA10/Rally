package com.rally.rally.service;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.dto.MemberResponse;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.service.ProfileService;
import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyMedia;
import com.rally.rally.dto.OpenRoleResponse;
import com.rally.rally.dto.OwnerSummary;
import com.rally.rally.dto.RallyMediaResponse;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.RallySummaryResponse;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
class RallyMapper {

    private final ProfileService profileService;

    RallyMapper(ProfileService profileService) {
        this.profileService = profileService;
    }

    List<RallySummaryResponse> toSummaryResponses(Collection<Rally> rallies) {
        if (rallies.isEmpty()) {
            return List.of();
        }

        Set<UUID> ownerIds = new LinkedHashSet<>();
        Set<Integer> skillIds = new LinkedHashSet<>();
        for (Rally rally : rallies) {
            ownerIds.add(rally.getOwnerId());
            for (OpenRole role : rally.getOpenRoles()) {
                skillIds.addAll(role.getRequiredSkillIds());
            }
        }

        Map<UUID, ProfileService.IdentityProfileSummary> owners = profileService.getIdentitySummariesByUserIds(ownerIds);
        Map<Integer, SkillResponse> skillsById = profileService.getSkillsByIds(skillIds);

        return rallies.stream()
                .map(rally -> {
                    ProfileService.IdentityProfileSummary owner = owners.get(rally.getOwnerId());
                    return new RallySummaryResponse(
                            rally.getId(),
                            rally.getTitle(),
                            new OwnerSummary(
                                    rally.getOwnerId(),
                                    owner != null ? owner.displayName() : "Unknown",
                                    owner != null ? owner.username() : null,
                                    owner != null ? owner.avatarUrl() : null
                            ),
                            rally.getCategory(),
                            rally.getStatus(),
                            rally.getRecruitmentStatus(),
                            rally.getMaxMembers(),
                            rally.getCurrentMemberCount(),
                            rally.getRecruitmentDeadline(),
                            rally.getProjectDeadline(),
                            toOpenRoleResponses(rally.getOpenRoles(), skillsById),
                            rally.getCreatedAt(),
                            rally.getLogoUrl(),
                            toGithubRepoUrl(rally.getGithubRepo())
                    );
                })
                .toList();
    }

    RallyResponse toDetailResponse(Rally rally, UUID currentUserId, List<MemberResponse> members) {
        boolean isMember = currentUserId != null && members != null;
        Set<Integer> skillIds = new LinkedHashSet<>();
        for (OpenRole role : rally.getOpenRoles()) {
            skillIds.addAll(role.getRequiredSkillIds());
        }

        Map<UUID, ProfileService.IdentityProfileSummary> owners = profileService.getIdentitySummariesByUserIds(Set.of(rally.getOwnerId()));
        ProfileService.IdentityProfileSummary owner = owners.get(rally.getOwnerId());
        Map<Integer, SkillResponse> skillsById = profileService.getSkillsByIds(skillIds);

        MemberRole currentUserRole = null;
        if (isMember) {
            currentUserRole = members.stream()
                    .filter(m -> m.userId().equals(currentUserId))
                    .findFirst()
                    .map(MemberResponse::role)
                    .orElse(null);
        }

        return new RallyResponse(
                rally.getId(),
                rally.getTitle(),
                rally.getDescription(),
                new OwnerSummary(
                        rally.getOwnerId(),
                        owner != null ? owner.displayName() : "Unknown",
                        owner != null ? owner.username() : null,
                        owner != null ? owner.avatarUrl() : null
                ),
                rally.getCategory(),
                rally.getStatus(),
                rally.getRecruitmentStatus(),
                rally.getMaxMembers(),
                rally.getCurrentMemberCount(),
                rally.getRecruitmentDeadline(),
                rally.getProjectDeadline(),
                rally.isPublic(),
                isMember,
                currentUserRole,
                toOpenRoleResponses(rally.getOpenRoles(), skillsById),
                isMember ? members : null,
                rally.getCreatedAt(),
                rally.getUpdatedAt(),
                rally.getLogoUrl(),
                toGithubRepoUrl(rally.getGithubRepo()),
                toMediaResponses(rally.getMediaItems())
        );
    }

    private String toGithubRepoUrl(String slug) {
        return slug != null && !slug.isBlank() ? "https://github.com/" + slug : null;
    }

    private List<RallyMediaResponse> toMediaResponses(List<RallyMedia> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .map(m -> new RallyMediaResponse(m.getId(), m.getImageUrl(), m.getCaption(), m.getDisplayOrder()))
                .toList();
    }

    private List<OpenRoleResponse> toOpenRoleResponses(List<OpenRole> roles, Map<Integer, SkillResponse> skillsById) {
        return roles.stream()
                .map(role -> new OpenRoleResponse(
                        role.getId(),
                        role.getTitle(),
                        role.getDescription(),
                        role.getSlotsTotal(),
                        role.getSlotsFilled(),
                        role.getSlotsAvailable(),
                        role.isFilled(),
                        role.getRequiredSkillIds().stream()
                                .map(skillsById::get)
                                .filter(java.util.Objects::nonNull)
                                .sorted(Comparator.comparing(SkillResponse::name))
                                .toList()
                ))
                .toList();
    }
}
