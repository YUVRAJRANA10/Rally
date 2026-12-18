package com.rally.profile.service;

import com.rally.profile.domain.Skill;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.dto.ProfileResponse;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.dto.UpdateProfileRequest;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.NotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
public class ProfileService {

    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 30;
    private static final String DEFAULT_USERNAME_PREFIX = "builder";
    private static final String SUFFIX_CHARS = "0123456789abcdefghijklmnopqrstuvwxyz";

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
        return createInitialProfile(userId, displayName, null);
    }

    /**
     * Creates the initial profile with an optional initial avatar URL (used for OAuth sign-ups).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UserProfile createInitialProfile(UUID userId, String displayName, String initialAvatarUrl) {
        String normalizedDisplayName = displayName.trim();
        String username = generateUniqueUsername(normalizedDisplayName, userId);
        UserProfile profile = new UserProfile(userId, normalizedDisplayName, username);
        String normalizedAvatar = normalizeOptional(initialAvatarUrl);
        if (normalizedAvatar != null && normalizedAvatar.length() <= 2048
                && normalizedAvatar.matches("^https?://.*")) {
            profile.setAvatarUrl(normalizedAvatar);
        }
        return profileRepository.save(profile);
    }

    @Transactional(readOnly = true)
    public String getDisplayName(UUID userId) {
        return profileRepository.findById(userId)
                .map(UserProfile::getDisplayName)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));
    }

    @Transactional(readOnly = true)
    public IdentityProfileSummary getIdentitySummary(UUID userId) {
        return profileRepository.findById(userId)
                .map(profile -> new IdentityProfileSummary(
                        profile.getDisplayName(),
                        profile.getUsername(),
                        profile.getAvatarUrl()))
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(UUID userId) {
        UserProfile profile = profileRepository.findWithSkillsByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));
        return toResponse(profile);
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfileByUsername(String rawUsername) {
        String trimmed = rawUsername == null ? "" : rawUsername.trim().toLowerCase(Locale.ROOT);
        String normalized = trimmed.startsWith("@") ? trimmed.substring(1) : trimmed;
        if (!StringUtils.hasText(normalized)) {
            throw new NotFoundException("Profile not found for username");
        }
        UserProfile profile = profileRepository.findWithSkillsByUsernameIgnoreCase(normalized)
                .orElseThrow(() -> new NotFoundException("Profile not found for username: @" + normalized));
        return toResponse(profile);
    }

    @Transactional
    public ProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        UserProfile profile = profileRepository.findWithSkillsByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));

        profile.setDisplayName(request.displayName().trim());
        if (request.username() != null) {
            String desiredUsername = request.username();
            if (!desiredUsername.equalsIgnoreCase(profile.getUsername())
                    && profileRepository.existsByUsernameIgnoreCaseAndUserIdNot(desiredUsername, userId)) {
                throw new ConflictException("Username @" + desiredUsername + " is already taken");
            }
            profile.setUsername(desiredUsername);
        }

        profile.setBio(normalizeOptional(request.bio()));
        profile.setAvatarUrl(normalizeOptional(request.avatarUrl()));
        profile.setGithubUrl(normalizeOptional(request.githubUrl()));
        profile.setPortfolioUrl(normalizeOptional(request.portfolioUrl()));
        profile.setAvailability(request.availability());

        Set<Skill> resolvedSkills = resolveSkills(request.skillIds());
        profile.setSkills(resolvedSkills);

        try {
            UserProfile saved = profileRepository.saveAndFlush(profile);
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Username is already taken");
        }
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

    @Transactional(readOnly = true)
    public Map<UUID, IdentityProfileSummary> getIdentitySummariesByUserIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return profileRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(
                        UserProfile::getUserId,
                        profile -> new IdentityProfileSummary(
                                profile.getDisplayName(),
                                profile.getUsername(),
                                profile.getAvatarUrl())
                ));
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
                profile.getUsername(),
                profile.getBio(),
                profile.getAvatarUrl(),
                profile.getGithubUrl(),
                profile.getPortfolioUrl(),
                profile.getAvailability(),
                skillResponses,
                profile.getUpdatedAt()
        );
    }

    private String generateUniqueUsername(String displayName, UUID userId) {
        String baseSlug = buildBaseSlug(displayName);
        if (!profileRepository.existsByUsernameIgnoreCase(baseSlug)) {
            return baseSlug;
        }

        String prefix = trimEdgeSeparators(baseSlug.substring(0, Math.min(baseSlug.length(), MAX_USERNAME_LENGTH - 6)));
        if (prefix.isEmpty()) {
            prefix = DEFAULT_USERNAME_PREFIX;
        }

        for (int attempt = 0; attempt < 12; attempt++) {
            String candidate = prefix + "-" + randomSuffix(5);
            if (!profileRepository.existsByUsernameIgnoreCase(candidate)) {
                return candidate;
            }
        }

        String uuidPrefix = trimEdgeSeparators(prefix.substring(0, Math.min(prefix.length(), MAX_USERNAME_LENGTH - 9)));
        if (uuidPrefix.isEmpty()) {
            uuidPrefix = DEFAULT_USERNAME_PREFIX;
        }
        String shortUuid = userId.toString().replace("-", "").substring(0, 8);
        return uuidPrefix + "-" + shortUuid;
    }

    private String buildBaseSlug(String displayName) {
        String raw = displayName == null
                ? ""
                : displayName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        String stripped = trimEdgeSeparators(raw);
        if (stripped.length() > MAX_USERNAME_LENGTH) {
            stripped = trimEdgeSeparators(stripped.substring(0, MAX_USERNAME_LENGTH));
        }
        if (stripped.isEmpty()) {
            stripped = DEFAULT_USERNAME_PREFIX;
        }
        if (stripped.length() < MIN_USERNAME_LENGTH) {
            stripped = stripped + "0".repeat(MIN_USERNAME_LENGTH - stripped.length());
        }
        return stripped;
    }

    private String trimEdgeSeparators(String value) {
        return value.replaceAll("^[-_]+|[-_]+$", "");
    }

    private String randomSuffix(int length) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(SUFFIX_CHARS.charAt(random.nextInt(SUFFIX_CHARS.length())));
        }
        return sb.toString();
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record IdentityProfileSummary(String displayName, String username, String avatarUrl) {
        public IdentityProfileSummary(String displayName, String username) {
            this(displayName, username, null);
        }
    }
}
