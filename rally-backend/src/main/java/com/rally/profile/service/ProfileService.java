package com.rally.profile.service;

import com.rally.profile.domain.Skill;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.dto.ProfileResponse;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.dto.UpdateProfileRequest;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.shared.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProfileService {

    private final ProfileRepository profileRepository;
    private final SkillRepository skillRepository;

    public ProfileService(ProfileRepository profileRepository, SkillRepository skillRepository) {
        this.profileRepository = profileRepository;
        this.skillRepository = skillRepository;
    }

    /**
     * Creates the initial profile for a newly registered user within the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UserProfile createInitialProfile(UUID userId, String displayName) {
        UserProfile profile = new UserProfile(userId, displayName);
        return profileRepository.save(profile);
    }

    @Transactional(readOnly = true)
    public String getDisplayName(UUID userId) {
        return profileRepository.findById(userId)
                .map(UserProfile::getDisplayName)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(UUID userId) {
        UserProfile profile = profileRepository.findWithSkillsByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));
        return toResponse(profile);
    }

    @Transactional
    public ProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        UserProfile profile = profileRepository.findWithSkillsByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));

        profile.setDisplayName(request.displayName().trim());
        profile.setBio(normalizeOptional(request.bio()));
        profile.setAvatarUrl(normalizeOptional(request.avatarUrl()));
        profile.setGithubUrl(normalizeOptional(request.githubUrl()));
        profile.setPortfolioUrl(normalizeOptional(request.portfolioUrl()));
        profile.setAvailability(request.availability());

        Set<Skill> resolvedSkills = resolveSkills(request.skillIds());
        profile.setSkills(resolvedSkills);

        UserProfile saved = profileRepository.saveAndFlush(profile);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SkillResponse> listSkills(String search) {
        List<Skill> skills = StringUtils.hasText(search)
                ? skillRepository.findByNameContainingIgnoreCaseOrderByNameAsc(search.trim())
                : skillRepository.findAllByOrderByNameAsc();

        return skills.stream()
                .map(skill -> new SkillResponse(skill.getId(), skill.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Integer, SkillResponse> getSkillsByIds(Collection<Integer> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        Set<Integer> uniqueIds = new LinkedHashSet<>(skillIds);
        List<Skill> found = skillRepository.findAllByIdIn(uniqueIds);
        if (found.size() != uniqueIds.size()) {
            throw new NotFoundException("One or more requested skills were not found");
        }
        return found.stream()
                .collect(Collectors.toMap(
                        Skill::getId,
                        skill -> new SkillResponse(skill.getId(), skill.getName()),
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> getDisplayNamesByUserIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return profileRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(UserProfile::getUserId, UserProfile::getDisplayName));
    }

    private Set<Skill> resolveSkills(Set<Integer> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        List<Skill> found = skillRepository.findAllByIdIn(skillIds);
        if (found.size() != skillIds.size()) {
            throw new NotFoundException("One or more requested skills were not found");
        }
        return new LinkedHashSet<>(found);
    }

    private ProfileResponse toResponse(UserProfile profile) {
        List<SkillResponse> skillResponses = profile.getSkills().stream()
                .map(skill -> new SkillResponse(skill.getId(), skill.getName()))
                .toList();

        return new ProfileResponse(
                profile.getUserId(),
                profile.getDisplayName(),
                profile.getBio(),
                profile.getAvatarUrl(),
                profile.getGithubUrl(),
                profile.getPortfolioUrl(),
                profile.getAvailability(),
                skillResponses,
                profile.getUpdatedAt()
        );
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
