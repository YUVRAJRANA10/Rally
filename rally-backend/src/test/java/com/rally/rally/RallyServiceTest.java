package com.rally.rally;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.domain.Membership;
import com.rally.membership.dto.MemberResponse;
import com.rally.membership.service.MembershipService;
import com.rally.notification.service.NotificationService;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.service.ProfileService;
import com.rally.profile.service.ProfileService.IdentityProfileSummary;
import com.rally.workspace.service.ActivityService;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.UpdateRallyRequest;
import com.rally.rally.dto.UpdateRallyStatusRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.repository.OpenRoleRepository;
import com.rally.rally.repository.RallyRepository;
import com.rally.rally.service.RallyService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.task.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RallyServiceTest {

    @Mock
    private RallyRepository rallyRepository;

    @Mock
    private OpenRoleRepository openRoleRepository;

    @Mock
    private MembershipService membershipService;

    @Mock
    private ProfileService profileService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private ActivityService activityService;

    @Mock
    private TaskRepository taskRepository;

    private RallyService rallyService;

    @BeforeEach
    void setUp() throws Exception {
        var ctor = Class.forName("com.rally.rally.service.RallyMapper")
                .getDeclaredConstructor(ProfileService.class);
        ctor.setAccessible(true);
        Object mapper = ctor.newInstance(profileService);

        var serviceCtor = RallyService.class.getDeclaredConstructors()[0];
        rallyService = (RallyService) serviceCtor.newInstance(
                rallyRepository, openRoleRepository, membershipService, profileService, notificationService, activityService, mapper, taskRepository);
    }

    @Test
    @DisplayName("Should create rally and owner membership atomically")
    void createRallyCreatesOwnerMembership() {
        UUID ownerId = UUID.randomUUID();
        UUID rallyId = UUID.randomUUID();

        when(profileService.getSkillsByIds(Set.of(1))).thenReturn(Map.of(1, new SkillResponse(1, "java")));
        when(profileService.getIdentitySummariesByUserIds(Set.of(ownerId)))
                .thenReturn(Map.of(ownerId, new IdentityProfileSummary("Yuvraj", "yuvraj")));
        when(rallyRepository.saveAndFlush(any(Rally.class))).thenAnswer(inv -> {
            Rally r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", rallyId);
            return r;
        });
        when(membershipService.createOwnerMembership(rallyId, ownerId))
                .thenReturn(new Membership(rallyId, ownerId, MemberRole.OWNER, null));
        when(membershipService.getActiveMembers(rallyId))
                .thenReturn(List.of(new MemberResponse(ownerId, "Yuvraj", "yuvraj", MemberRole.OWNER, Instant.now())));

        CreateRallyRequest req = new CreateRallyRequest(
                "Rally Platform",
                "Building a team formation and workspace platform.",
                RallyCategory.STARTUP,
                5,
                null,
                null,
                true,
                List.of(new OpenRoleRequest("Backend Dev", "Spring Boot APIs", 2, Set.of(1)))
        );

        RallyResponse res = rallyService.createRally(ownerId, req);

        verify(membershipService).createOwnerMembership(rallyId, ownerId);
        assertThat(res.id()).isEqualTo(rallyId);
        assertThat(res.currentMemberCount()).isEqualTo(1);
        assertThat(res.status()).isEqualTo(RallyStatus.ACTIVE);
        assertThat(res.recruitmentStatus()).isEqualTo(RecruitmentStatus.OPEN);
        assertThat(res.isMember()).isTrue();
        assertThat(res.currentUserRole()).isEqualTo(MemberRole.OWNER);
    }

    @Test
    @DisplayName("Should reject recruitment deadline after project deadline")
    void createRallyRejectsInvalidDeadlines() {
        Instant now = Instant.now();
        CreateRallyRequest req = new CreateRallyRequest(
                "Hackathon Squad",
                "Building an app in 48 hours.",
                RallyCategory.HACKATHON,
                4,
                now.plusSeconds(7200),
                now.plusSeconds(3600),
                true,
                List.of()
        );

        assertThatThrownBy(() -> rallyService.createRally(UUID.randomUUID(), req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("deadline");
    }

    @Test
    @DisplayName("Should close recruitment when transitioning ACTIVE to COMPLETED and forbid invalid transitions")
    void statusTransitionsEnforced() {
        UUID ownerId = UUID.randomUUID();
        UUID rallyId = UUID.randomUUID();
        Rally rally = new Rally(ownerId, "Project X", "Detailed description here",
                RallyCategory.ACADEMIC, 4, null, null, true);
        ReflectionTestUtils.setField(rally, "id", rallyId);

        when(rallyRepository.findByIdForUpdate(rallyId)).thenReturn(Optional.of(rally));
        when(rallyRepository.saveAndFlush(any(Rally.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileService.getIdentitySummariesByUserIds(Set.of(ownerId)))
                .thenReturn(Map.of(ownerId, new IdentityProfileSummary("Owner", "owner")));
        when(membershipService.getActiveMembers(rallyId)).thenReturn(List.of());

        RallyResponse completed = rallyService.updateStatus(
                rallyId, ownerId, new UpdateRallyStatusRequest(RallyStatus.COMPLETED));
        assertThat(completed.status()).isEqualTo(RallyStatus.COMPLETED);
        assertThat(completed.recruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);

        assertThatThrownBy(() -> rallyService.updateStatus(
                rallyId, ownerId, new UpdateRallyStatusRequest(RallyStatus.ACTIVE)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("Should forbid opening recruitment when team is full or rally is archived")
    void recruitmentCannotOpenAtCapacityOrWhenInactive() {
        UUID ownerId = UUID.randomUUID();
        UUID rallyId = UUID.randomUUID();
        Rally rally = new Rally(ownerId, "Full Squad", "Detailed description here",
                RallyCategory.HACKATHON, 2, null, null, true);
        ReflectionTestUtils.setField(rally, "id", rallyId);
        rally.setCurrentMemberCount(2);
        rally.setRecruitmentStatus(RecruitmentStatus.CLOSED);

        when(rallyRepository.findByIdForUpdate(rallyId)).thenReturn(Optional.of(rally));

        assertThatThrownBy(() -> rallyService.updateRecruitmentStatus(
                rallyId, ownerId, new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("capacity");

        rally.setStatus(RallyStatus.ARCHIVED);
        assertThatThrownBy(() -> rallyService.updateRally(
                rallyId, ownerId, new UpdateRallyRequest("New", "Updated description", RallyCategory.HACKATHON, 3, null, null, true, List.of())))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Archived");
    }
}
