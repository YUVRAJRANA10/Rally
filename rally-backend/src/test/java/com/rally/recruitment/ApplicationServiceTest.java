package com.rally.recruitment;

import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.profile.service.ProfileService.IdentityProfileSummary;
import com.rally.workspace.service.ActivityService;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.service.RallyQueryService;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.Application;
import com.rally.recruitment.domain.ApplicationStatus;
import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.service.ApplicationService;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private RallyService rallyService;

    @Mock
    private RallyQueryService rallyQueryService;

    @Mock
    private MembershipService membershipService;

    @Mock
    private RallyAuthorizationService rallyAuthorizationService;

    @Mock
    private ProfileService profileService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private ActivityService activityService;

    @Mock
    private DiscordWebhookService discordWebhookService;

    private ApplicationService applicationService;

    @BeforeEach
    void setUp() {
        applicationService = new ApplicationService(
                applicationRepository,
                rallyService,
                rallyQueryService,
                membershipService,
                rallyAuthorizationService,
                profileService,
                notificationService,
                activityService,
                discordWebhookService
        );
    }

    @Test
    @DisplayName("Should submit pending application and normalize whitespace")
    void submitApplicationSuccess() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        Rally rally = new Rally(ownerId, "Build AI Tutor", "Detailed desc", RallyCategory.STARTUP, 4, null, null, true);
        ReflectionTestUtils.setField(rally, "id", rallyId);

        when(rallyService.lockRally(rallyId)).thenReturn(rally);
        when(membershipService.isActiveMember(rallyId, applicantId)).thenReturn(false);
        when(applicationRepository.existsByRallyIdAndApplicantIdAndStatus(rallyId, applicantId, ApplicationStatus.PENDING))
                .thenReturn(false);
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> {
            Application a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", appId);
            return a;
        });
        when(rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))).thenReturn(Map.of(rallyId, "Build AI Tutor"));
        when(profileService.getIdentitySummariesByUserIds(Set.of(applicantId)))
                .thenReturn(Map.of(applicantId, new IdentityProfileSummary("Jane Doe", "jane-doe")));
        when(rallyQueryService.getOpenRoleTitlesByIds(Set.of(roleId))).thenReturn(Map.of(roleId, "Backend Dev"));

        ApplicationResponse res = applicationService.submitApplication(
                rallyId, applicantId, new SubmitApplicationRequest(roleId, "  I can build Spring Boot APIs  "));

        assertThat(res.id()).isEqualTo(appId);
        assertThat(res.status()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(res.message()).isEqualTo("I can build Spring Boot APIs");
        assertThat(res.rallyTitle()).isEqualTo("Build AI Tutor");
        assertThat(res.applicantDisplayName()).isEqualTo("Jane Doe");
        assertThat(res.applicantUsername()).isEqualTo("jane-doe");
        assertThat(res.openRoleTitle()).isEqualTo("Backend Dev");
    }

    @Test
    @DisplayName("Should reject duplicate pending application or active member applying")
    void submitApplicationConflicts() {
        UUID rallyId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Rally publicRally = new Rally(UUID.randomUUID(), "Public Rally", "Desc", RallyCategory.STARTUP, 4, null, null, true);
        ReflectionTestUtils.setField(publicRally, "id", rallyId);
        when(rallyService.lockRally(rallyId)).thenReturn(publicRally);

        when(membershipService.isActiveMember(rallyId, userId)).thenReturn(true);
        assertThatThrownBy(() -> applicationService.submitApplication(rallyId, userId, new SubmitApplicationRequest(null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already an active member");

        when(membershipService.isActiveMember(rallyId, userId)).thenReturn(false);
        when(applicationRepository.existsByRallyIdAndApplicantIdAndStatus(rallyId, userId, ApplicationStatus.PENDING))
                .thenReturn(true);
        assertThatThrownBy(() -> applicationService.submitApplication(rallyId, userId, new SubmitApplicationRequest(null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("pending application");

        when(applicationRepository.existsByRallyIdAndApplicantIdAndStatus(rallyId, userId, ApplicationStatus.PENDING))
                .thenReturn(false);
        when(applicationRepository.saveAndFlush(any(Application.class)))
                .thenThrow(new DataIntegrityViolationException("uq_one_pending_application_per_user"));
        assertThatThrownBy(() -> applicationService.submitApplication(rallyId, userId, new SubmitApplicationRequest(null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("pending application");
    }

    @Test
    @DisplayName("Should reject non-member applications to private rallies without validating roles or capacity")
    void submitApplicationRejectsPrivateRallyWithoutLeakingDetails() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();

        Rally privateRally = new Rally(ownerId, "Secret Stealth Project", "Confidential", RallyCategory.STARTUP, 2, null, null, false);
        ReflectionTestUtils.setField(privateRally, "id", rallyId);

        when(rallyService.lockRally(rallyId)).thenReturn(privateRally);
        when(membershipService.isActiveMember(rallyId, applicantId)).thenReturn(false);

        assertThatThrownBy(() -> applicationService.submitApplication(
                rallyId, applicantId, new SubmitApplicationRequest(roleId, "Let me join")))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Private rallies are invite-only and do not accept applications");

        verify(rallyService, never()).validateRecruitmentOpenAndRole(any(), any());
    }

    @Test
    @DisplayName("Should accept pending application, claim role slot, create membership, and increment member count")
    void acceptApplicationSuccess() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        Rally rally = new Rally(ownerId, "Rally X", "Desc", RallyCategory.HACKATHON, 3, null, null, true);
        ReflectionTestUtils.setField(rally, "id", rallyId);

        Application application = new Application(rallyId, applicantId, roleId, "Ready to help");
        ReflectionTestUtils.setField(application, "id", appId);

        when(rallyService.lockAndValidateForRecruitment(rallyId, null)).thenReturn(rally);
        when(applicationRepository.findByIdAndRallyIdForUpdate(appId, rallyId)).thenReturn(Optional.of(application));
        when(membershipService.isActiveMember(rallyId, applicantId)).thenReturn(false);
        when(applicationRepository.saveAndFlush(application)).thenReturn(application);
        when(rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))).thenReturn(Map.of(rallyId, "Rally X"));
        when(profileService.getIdentitySummariesByUserIds(Set.of(applicantId)))
                .thenReturn(Map.of(applicantId, new IdentityProfileSummary("Alex", "alex")));
        when(rallyQueryService.getOpenRoleTitlesByIds(Set.of(roleId))).thenReturn(Map.of(roleId, "Frontend"));

        ApplicationResponse res = applicationService.acceptApplication(rallyId, appId, ownerId);

        assertThat(res.status()).isEqualTo(ApplicationStatus.ACCEPTED);
        assertThat(res.reviewedBy()).isEqualTo(ownerId);
        assertThat(res.reviewedAt()).isNotNull();
        verify(rallyService).claimOpenRoleSlot(rallyId, roleId);
        verify(membershipService).createMemberMembership(rallyId, applicantId, roleId);
        verify(rallyService).incrementMemberCountAndCloseIfFull(rally);
    }

    @Test
    @DisplayName("Should fail acceptance when role slot is full without creating membership")
    void acceptApplicationFailsWhenRoleFull() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        Rally rally = new Rally(ownerId, "Rally X", "Desc", RallyCategory.HACKATHON, 4, null, null, true);
        Application application = new Application(rallyId, applicantId, roleId, "Msg");
        ReflectionTestUtils.setField(application, "id", appId);

        when(rallyService.lockAndValidateForRecruitment(rallyId, null)).thenReturn(rally);
        when(applicationRepository.findByIdAndRallyIdForUpdate(appId, rallyId)).thenReturn(Optional.of(application));
        when(membershipService.isActiveMember(rallyId, applicantId)).thenReturn(false);
        doThrow(new ConflictException("Selected open role is already filled"))
                .when(rallyService).claimOpenRoleSlot(rallyId, roleId);

        assertThatThrownBy(() -> applicationService.acceptApplication(rallyId, appId, ownerId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already filled");

        verify(membershipService, never()).createMemberMembership(any(), any(), any());
        verify(rallyService, never()).incrementMemberCountAndCloseIfFull(any());
    }

    @Test
    @DisplayName("Should reject non-pending transitions on accept, reject, and withdraw")
    void stateTransitionGuards() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        Application application = new Application(rallyId, applicantId, null, "Hello");
        application.reject(ownerId, java.time.Instant.now());
        ReflectionTestUtils.setField(application, "id", appId);

        when(applicationRepository.findByIdAndRallyIdForUpdate(appId, rallyId)).thenReturn(Optional.of(application));
        when(rallyService.lockAndValidateForRecruitment(rallyId, null)).thenReturn(
                new Rally(ownerId, "T", "D", RallyCategory.STARTUP, 4, null, null, true));

        assertThatThrownBy(() -> applicationService.acceptApplication(rallyId, appId, ownerId))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> applicationService.rejectApplication(rallyId, appId, ownerId))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> applicationService.withdrawApplication(rallyId, appId, applicantId))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("Should enforce applicant ownership on withdraw and owner/applicant visibility on get")
    void authorizationGuards() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID applicantId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        Application application = new Application(rallyId, applicantId, null, "Let me in");
        ReflectionTestUtils.setField(application, "id", appId);

        when(applicationRepository.findByIdAndRallyIdForUpdate(appId, rallyId)).thenReturn(Optional.of(application));
        assertThatThrownBy(() -> applicationService.withdrawApplication(rallyId, appId, outsiderId))
                .isInstanceOf(ForbiddenException.class);

        when(applicationRepository.findByIdAndRallyId(appId, rallyId)).thenReturn(Optional.of(application));
        when(rallyAuthorizationService.isOwner(rallyId, outsiderId)).thenReturn(false);
        assertThatThrownBy(() -> applicationService.getApplication(rallyId, appId, outsiderId))
                .isInstanceOf(ForbiddenException.class);

        when(applicationRepository.findByIdAndRallyId(appId, rallyId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> applicationService.getApplication(rallyId, appId, ownerId))
                .isInstanceOf(NotFoundException.class);
    }
}
