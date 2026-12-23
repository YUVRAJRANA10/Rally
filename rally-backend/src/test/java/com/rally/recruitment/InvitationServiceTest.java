package com.rally.recruitment;

import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.service.MembershipService;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.profile.service.ProfileService.IdentityProfileSummary;
import com.rally.workspace.service.ActivityService;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.service.RallyQueryService;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.Invitation;
import com.rally.recruitment.domain.InvitationStatus;
import com.rally.recruitment.dto.InvitationResponse;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.recruitment.service.InvitationService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvitationServiceTest {

    @Mock
    private InvitationRepository invitationRepository;

    @Mock
    private RallyService rallyService;

    @Mock
    private RallyQueryService rallyQueryService;

    @Mock
    private MembershipService membershipService;

    @Mock
    private ProfileService profileService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private ActivityService activityService;

    @Mock
    private DiscordWebhookService discordWebhookService;

    private InvitationService invitationService;

    @BeforeEach
    void setUp() {
        invitationService = new InvitationService(
                invitationRepository,
                rallyService,
                rallyQueryService,
                membershipService,
                profileService,
                notificationService,
                activityService,
                discordWebhookService
        );
    }

    @Test
    @DisplayName("Should send pending invitation for private or public rally and replace expired pending invite")
    void sendInvitationSuccessAndExpiredReplacement() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID inviteeId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID newInviteId = UUID.randomUUID();

        Rally privateRally = new Rally(ownerId, "Stealth Team", "Private build", RallyCategory.STARTUP, 4, null, null, false);
        ReflectionTestUtils.setField(privateRally, "id", rallyId);

        Invitation expiredExisting = new Invitation(
                rallyId, inviteeId, ownerId, null, "Old invite", Instant.now().minus(1, ChronoUnit.DAYS));

        when(rallyService.lockAndValidateForRecruitment(rallyId, roleId)).thenReturn(privateRally);
        when(profileService.getDisplayName(inviteeId)).thenReturn("Invitee User");
        when(membershipService.isActiveMember(rallyId, inviteeId)).thenReturn(false);
        when(invitationRepository.findByRallyIdAndInviteeIdAndStatus(rallyId, inviteeId, InvitationStatus.PENDING))
                .thenReturn(Optional.of(expiredExisting));
        when(invitationRepository.saveAndFlush(any(Invitation.class))).thenAnswer(inv -> {
            Invitation saved = inv.getArgument(0);
            if (saved != expiredExisting) {
                ReflectionTestUtils.setField(saved, "id", newInviteId);
            }
            return saved;
        });
        when(rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))).thenReturn(Map.of(rallyId, "Stealth Team"));
        when(profileService.getIdentitySummariesByUserIds(Set.of(ownerId, inviteeId)))
                .thenReturn(Map.of(
                        ownerId, new IdentityProfileSummary("Owner", "owner"),
                        inviteeId, new IdentityProfileSummary("Invitee User", "invitee-user")
                ));
        when(rallyQueryService.getOpenRoleTitlesByIds(Set.of(roleId))).thenReturn(Map.of(roleId, "Backend"));

        InvitationResponse res = invitationService.sendInvitation(
                rallyId, ownerId, new SendInvitationRequest(inviteeId, roleId, "  Join our stealth team  ", null));

        assertThat(expiredExisting.getStatus()).isEqualTo(InvitationStatus.EXPIRED);
        assertThat(res.id()).isEqualTo(newInviteId);
        assertThat(res.status()).isEqualTo(InvitationStatus.PENDING);
        assertThat(res.message()).isEqualTo("Join our stealth team");
        assertThat(res.expiresAt()).isAfter(Instant.now());
    }

    @Test
    @DisplayName("Should reject non-future expiration, active member, and live pending invitation")
    void sendInvitationValidationAndConflicts() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID inviteeId = UUID.randomUUID();

        assertThatThrownBy(() -> invitationService.sendInvitation(
                rallyId,
                ownerId,
                new SendInvitationRequest(inviteeId, null, null, Instant.now().minusSeconds(60))))
                .isInstanceOf(BadRequestException.class);

        when(profileService.getDisplayName(inviteeId)).thenReturn("Member User");
        when(membershipService.isActiveMember(rallyId, inviteeId)).thenReturn(true);
        assertThatThrownBy(() -> invitationService.sendInvitation(
                rallyId, ownerId, new SendInvitationRequest(inviteeId, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already an active member");

        when(membershipService.isActiveMember(rallyId, inviteeId)).thenReturn(false);
        when(invitationRepository.findByRallyIdAndInviteeIdAndStatus(rallyId, inviteeId, InvitationStatus.PENDING))
                .thenReturn(Optional.of(new Invitation(
                        rallyId, inviteeId, ownerId, null, null, Instant.now().plus(2, ChronoUnit.DAYS))));

        assertThatThrownBy(() -> invitationService.sendInvitation(
                rallyId, ownerId, new SendInvitationRequest(inviteeId, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("pending invitation");
    }

    @Test
    @DisplayName("Should enforce invitee authorization, expiration check, and atomic accept flow")
    void acceptAndDeclineGuardsAndFlow() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID inviteeId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID inviteId = UUID.randomUUID();

        Rally rally = new Rally(ownerId, "Team", "Desc", RallyCategory.STARTUP, 3, null, null, false);
        ReflectionTestUtils.setField(rally, "id", rallyId);

        Invitation invite = new Invitation(
                rallyId, inviteeId, ownerId, roleId, "Welcome", Instant.now().plus(2, ChronoUnit.DAYS));
        ReflectionTestUtils.setField(invite, "id", inviteId);

        when(invitationRepository.findRallyIdById(inviteId)).thenReturn(Optional.of(rallyId));
        when(rallyService.lockAndValidateForRecruitment(rallyId, null)).thenReturn(rally);
        when(invitationRepository.findByIdForUpdate(inviteId)).thenReturn(Optional.of(invite));

        assertThatThrownBy(() -> invitationService.acceptInvitation(inviteId, outsiderId))
                .isInstanceOf(ForbiddenException.class);

        when(membershipService.isActiveMember(rallyId, inviteeId)).thenReturn(false);
        when(invitationRepository.saveAndFlush(invite)).thenReturn(invite);
        when(rallyQueryService.getRallyTitlesByIds(Set.of(rallyId))).thenReturn(Map.of(rallyId, "Team"));
        when(profileService.getIdentitySummariesByUserIds(Set.of(ownerId, inviteeId)))
                .thenReturn(Map.of(
                        ownerId, new IdentityProfileSummary("Owner", "owner"),
                        inviteeId, new IdentityProfileSummary("Invitee", "invitee")
                ));
        when(rallyQueryService.getOpenRoleTitlesByIds(Set.of(roleId))).thenReturn(Map.of(roleId, "Designer"));

        InvitationResponse accepted = invitationService.acceptInvitation(inviteId, inviteeId);
        assertThat(accepted.status()).isEqualTo(InvitationStatus.ACCEPTED);
        verify(rallyService).claimOpenRoleSlot(rallyId, roleId);
        verify(membershipService).createMemberMembership(rallyId, inviteeId, roleId);
        verify(rallyService).incrementMemberCountAndCloseIfFull(rally);

        // Expired invite cannot be accepted
        UUID expiredId = UUID.randomUUID();
        Invitation expired = new Invitation(
                rallyId, inviteeId, ownerId, roleId, "Expired", Instant.now().minusSeconds(10));
        ReflectionTestUtils.setField(expired, "id", expiredId);
        when(invitationRepository.findRallyIdById(expiredId)).thenReturn(Optional.of(rallyId));
        when(invitationRepository.findByIdForUpdate(expiredId)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> invitationService.acceptInvitation(expiredId, inviteeId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");
        verify(membershipService, never()).createMemberMembership(rallyId, inviteeId, null);
    }
}
