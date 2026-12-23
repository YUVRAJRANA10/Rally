package com.rally.profile;

import com.rally.profile.domain.Availability;
import com.rally.profile.domain.Skill;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.dto.ProfileResponse;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.dto.UpdateProfileRequest;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private SkillRepository skillRepository;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        profileService = new ProfileService(profileRepository, skillRepository);
    }

    @Test
    @DisplayName("Should update profile fields, normalize optional strings and username, and attach resolved skills")
    void updateProfileSuccess() {
        UUID userId = UUID.randomUUID();
        UserProfile existing = new UserProfile(userId, "Old Name", "old-name");

        Skill javaSkill = new Skill("java");
        ReflectionTestUtils.setField(javaSkill, "id", 1);
        Skill springSkill = new Skill("spring-boot");
        ReflectionTestUtils.setField(springSkill, "id", 2);

        when(profileRepository.findWithSkillsByUserId(userId)).thenReturn(Optional.of(existing));
        when(profileRepository.existsByUsernameIgnoreCaseAndUserIdNot("new-name", userId)).thenReturn(false);
        when(skillRepository.findAllByIdIn(Set.of(1, 2))).thenReturn(List.of(javaSkill, springSkill));
        when(profileRepository.saveAndFlush(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileRequest request = new UpdateProfileRequest(
                "  New Name ",
                "  Building Rally  ",
                "",
                "https://github.com/yuvraj",
                "   ",
                "  https://linkedin.com/in/yuvraj  ",
                Availability.PART_TIME,
                java.util.List.of("fri", "MON", "fri", "WED"),
                Set.of(1, 2),
                "  @New-Name "
        );

        ProfileResponse response = profileService.updateProfile(userId, request);

        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.displayName()).isEqualTo("New Name");
        assertThat(response.username()).isEqualTo("new-name");
        assertThat(response.bio()).isEqualTo("Building Rally");
        assertThat(response.avatarUrl()).isNull();
        assertThat(response.githubUrl()).isEqualTo("https://github.com/yuvraj");
        assertThat(response.portfolioUrl()).isNull();
        assertThat(response.linkedinUrl()).isEqualTo("https://linkedin.com/in/yuvraj");
        assertThat(response.availability()).isEqualTo(Availability.PART_TIME);
        assertThat(response.availableDays()).containsExactly("MON", "WED", "FRI");
        assertThat(response.skills()).extracting(SkillResponse::name).containsExactlyInAnyOrder("java", "spring-boot");
    }

    @Test
    @DisplayName("Should reject duplicate username with ConflictException")
    void updateProfileDuplicateUsernameThrowsConflict() {
        UUID userId = UUID.randomUUID();
        UserProfile existing = new UserProfile(userId, "Alice", "alice");
        when(profileRepository.findWithSkillsByUserId(userId)).thenReturn(Optional.of(existing));
        when(profileRepository.existsByUsernameIgnoreCaseAndUserIdNot("taken-handle", userId)).thenReturn(true);

        UpdateProfileRequest request = new UpdateProfileRequest(
                "Alice", null, null, null, null, null, Set.of(), "taken-handle"
        );

        assertThatThrownBy(() -> profileService.updateProfile(userId, request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already taken");
    }

    @Test
    @DisplayName("Should append unique suffix when generating initial username for duplicate display name")
    void createInitialProfileHandlesCollidingDisplayName() {
        UUID userId = UUID.randomUUID();
        when(profileRepository.existsByUsernameIgnoreCase("yuvraj-singh")).thenReturn(true);
        when(profileRepository.existsByUsernameIgnoreCase(org.mockito.ArgumentMatchers.startsWith("yuvraj-singh-")))
                .thenReturn(false);
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UserProfile created = profileService.createInitialProfile(userId, "Yuvraj Singh");

        assertThat(created.getUsername()).startsWith("yuvraj-singh-");
        assertThat(created.getUsername()).matches("^[a-z0-9][a-z0-9_-]{1,28}[a-z0-9]$");
    }

    @Test
    @DisplayName("Should throw NotFoundException when any requested skill ID does not exist")
    void updateProfileUnknownSkillThrowsNotFound() {
        UUID userId = UUID.randomUUID();
        when(profileRepository.findWithSkillsByUserId(userId))
                .thenReturn(Optional.of(new UserProfile(userId, "Alice", "alice")));
        when(skillRepository.findAllByIdIn(Set.of(1, 999))).thenReturn(List.of(new Skill("java")));

        UpdateProfileRequest request = new UpdateProfileRequest(
                "Alice", null, null, null, null, null, Set.of(1, 999), null
        );

        assertThatThrownBy(() -> profileService.updateProfile(userId, request))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("skills");
    }

    @Test
    @DisplayName("Should list all skills or filter by search query")
    void listSkillsFiltersProperly() {
        Skill java = new Skill("java");
        ReflectionTestUtils.setField(java, "id", 1);
        Skill react = new Skill("react");
        ReflectionTestUtils.setField(react, "id", 6);

        when(skillRepository.findAllByOrderByNameAsc()).thenReturn(List.of(java, react));
        when(skillRepository.findByNameContainingIgnoreCaseOrderByNameAsc("jav")).thenReturn(List.of(java));

        assertThat(profileService.listSkills(null)).hasSize(2);
        assertThat(profileService.listSkills("  ")).hasSize(2);
        assertThat(profileService.listSkills(" jav ")).extracting(SkillResponse::name).containsExactly("java");
    }
}
