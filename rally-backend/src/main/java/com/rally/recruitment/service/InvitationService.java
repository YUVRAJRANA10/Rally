package com.rally.recruitment.service;

import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.service.MembershipService;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.domain.Rally;
import com.rally.rally.service.RallyQueryService;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.Invitation;
import com.rally.recruitment.domain.InvitationStatus;
import com.rally.recruitment.dto.InvitationResponse;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.workspace.service.ActivityService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class InvitationService {

    private static final long DEFAULT_EXPIRY_DAYS = 7;

    private final InvitationRepository invitationRepository;
    private final RallyService rallyService;
    private final RallyQueryService rallyQueryService;
    private final MembershipService membershipService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ActivityService activityService;
    private final DiscordWebhookService discordWebhookService;

    public InvitationService(
            InvitationRepository invitationRepository,
            RallyService rallyService,
            RallyQueryService rallyQueryService,
            MembershipService membershipService,
            ProfileService profileService,
            NotificationService notificationService,
            ActivityService activityService,
            DiscordWebhookService discordWebhookService) {
        this.invitationRepository = invitationRepository;
        this.rallyService = rallyService;
        this.rallyQueryService = rallyQueryService;
        this.membershipService = membershipService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.activityService = activityService;
        this.discordWebhookService = discordWebhookService;
    }

    @Transactional
    public InvitationResponse sendInvitation(UUID rallyId, UUID inviterId, SendInvitationRequest request) {
        Instant now = Instant.now();
        if (request.expiresAt() != null && !request.expiresAt().isAfter(now)) {
            throw new BadRequestException("Invitation expiration must be in the future");
        }
        Instant expiresAt = request.expiresAt() != null
                ? request.expiresAt()
                : now.plus(DEFAULT_EXPIRY_DAYS, ChronoUnit.DAYS);

        Rally rally = rallyService.lockAndValidateForRecruitment(rallyId, request.openRoleId());
        profileService.getDisplayName(request.inviteeId());

        if (membershipService.isActiveMember(rallyId, request.inviteeId())) {
            throw new ConflictException("User is already an active member of this rally");
        }

        Optional<Invitation> existingPending = invitationRepository.findByRallyIdAndInviteeIdAndStatus(
                rallyId, request.inviteeId(), InvitationStatus.PENDING);
        if (existingPending.isPresent()) {
            Invitation existing = existingPending.get();
            if (existing.isExpired(now)) {
                existing.markExpired();
                invitationRepository.saveAndFlush(existing);
            } else {
                throw new ConflictException("User already has a pending invitation for this rally");
            }
        }

        String normalizedMessage = StringUtils.hasText(request.message()) ? request.message().trim() : null;
        Invitation invitation = new Invitation(
                rallyId,
                request.inviteeId(),
                inviterId,
                request.openRoleId(),
                normalizedMessage,
                expiresAt
        );

        try {
            Invitation saved = invitationRepository.saveAndFlush(invitation);
            notificationService.createNotification(
                    saved.getInviteeId(),
                    rallyId,
                    NotificationType.INVITATION_RECEIVED,
                    "Invitation to join " + rally.getTitle(),
                    "You have been invited to join this rally.",
                    Map.of("invitationId", saved.getId().toString(), "invitedBy", inviterId.toString())
            );
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("User already has a pending invitation for this rally");
        }
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> listRallyInvitations(UUID rallyId, InvitationStatus statusFilter) {
        List<Invitation> invitations = statusFilter != null
                ? invitationRepository.findAllByRallyIdAndStatusOrderByCreatedAtDesc(rallyId, statusFilter)
                : invitationRepository.findAllByRallyIdOrderByCreatedAtDesc(rallyId);
        return toResponses(invitations);
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> getMyInvitations(UUID inviteeId, InvitationStatus statusFilter) {
        List<Invitation> invitations = statusFilter != null
                ? invitationRepository.findAllByInviteeIdAndStatusOrderByCreatedAtDesc(inviteeId, statusFilter)
                : invitationRepository.findAllByInviteeIdOrderByCreatedAtDesc(inviteeId);
        return toResponses(invitations);
    }

    @Transactional
    public InvitationResponse acceptInvitation(UUID invitationId, UUID currentUserId) {
        UUID rallyId = invitationRepository.findRallyIdById(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));

        Rally rally = rallyService.lockAndValidateForRecruitment(rallyId, null);

        Invitation invitation = invitationRepository.findByIdForUpdate(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));

        if (!invitation.getInviteeId().equals(currentUserId)) {
            throw new ForbiddenException("Only the invitee can accept this invitation");
        }

        invitation.accept(Instant.now());

        if (membershipService.isActiveMember(rallyId, currentUserId)) {
            throw new ConflictException("You are already an active member of this rally");
        }

        rallyService.claimOpenRoleSlot(rallyId, invitation.getOpenRoleId());

        Invitation saved = invitationRepository.saveAndFlush(invitation);
        membershipService.createMemberMembership(rallyId, currentUserId, saved.getOpenRoleId());
        rallyService.incrementMemberCountAndCloseIfFull(rally);
        notificationService.createNotification(
                saved.getInvitedBy(),
                rallyId,
                NotificationType.INVITATION_ACCEPTED,
                "Invitation accepted: " + rally.getTitle(),
                "Your rally invitation was accepted.",
                Map.of("invitationId", saved.getId().toString(), "inviteeId", currentUserId.toString())
        );
        String memberName = profileService.getDisplayName(currentUserId);
        activityService.recordEvent(
                rallyId,
                currentUserId,
                "MEMBER_JOINED",
                memberName + " joined the rally",
                Map.of("source", "INVITATION", "invitationId", saved.getId().toString())
        );
        discordWebhookService.notifyMemberJoined(rallyId, rally.getTitle(), memberName, "Direct invitation");

        return toResponse(saved);
    }

    @Transactional
    public InvitationResponse declineInvitation(UUID invitationId, UUID currentUserId) {
        UUID rallyId = invitationRepository.findRallyIdById(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));

        Rally rally = rallyService.lockRally(rallyId);

        Invitation invitation = invitationRepository.findByIdForUpdate(invitationId)
                .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));

        if (!invitation.getInviteeId().equals(currentUserId)) {
            throw new ForbiddenException("Only the invitee can decline this invitation");
        }

        invitation.decline(Instant.now());
        Invitation saved = invitationRepository.saveAndFlush(invitation);
        notificationService.createNotification(
                saved.getInvitedBy(),
                rallyId,
                NotificationType.INVITATION_DECLINED,
                "Invitation declined: " + rally.getTitle(),
                "Your rally invitation was declined.",
                Map.of("invitationId", saved.getId().toString(), "inviteeId", currentUserId.toString())
        );
        return toResponse(saved);
    }

    @Transactional
    public void cancelInvitation(UUID rallyId, UUID invitationId) {
        rallyService.lockRally(rallyId);

        Invitation invitation = invitationRepository.findByIdAndRallyIdForUpdate(invitationId, rallyId)
                .orElseThrow(() -> new NotFoundException("Invitation not found: " + invitationId));

        invitation.cancel();
        invitationRepository.saveAndFlush(invitation);
    }

    private InvitationResponse toResponse(Invitation invitation) {
        return toResponses(List.of(invitation)).get(0);
    }

    private List<InvitationResponse> toResponses(List<Invitation> invitations) {
        if (invitations.isEmpty()) {
            return List.of();
        }

        Set<UUID> rallyIds = new HashSet<>();
        Set<UUID> userIds = new HashSet<>();
        Set<UUID> openRoleIds = new HashSet<>();
        for (Invitation inv : invitations) {
            rallyIds.add(inv.getRallyId());
            userIds.add(inv.getInviteeId());
            userIds.add(inv.getInvitedBy());
            if (inv.getOpenRoleId() != null) {
                openRoleIds.add(inv.getOpenRoleId());
            }
        }

        Map<UUID, String> rallyTitles = rallyQueryService.getRallyTitlesByIds(rallyIds);
        var identities = profileService.getIdentitySummariesByUserIds(userIds);
        Map<UUID, String> roleTitles = openRoleIds.isEmpty()
                ? Map.of()
                : rallyQueryService.getOpenRoleTitlesByIds(openRoleIds);

        return invitations.stream()
                .map(inv -> {
                    var invitee = identities.get(inv.getInviteeId());
                    var inviter = identities.get(inv.getInvitedBy());
                    return new InvitationResponse(
                            inv.getId(),
                            inv.getRallyId(),
                            rallyTitles.getOrDefault(inv.getRallyId(), "Unknown"),
                            inv.getInviteeId(),
                            invitee != null ? invitee.displayName() : "Unknown",
                            invitee != null ? invitee.username() : null,
                            invitee != null ? invitee.avatarUrl() : null,
                            inv.getInvitedBy(),
                            inviter != null ? inviter.displayName() : "Unknown",
                            inviter != null ? inviter.username() : null,
                            inviter != null ? inviter.avatarUrl() : null,
                            inv.getOpenRoleId(),
                            inv.getOpenRoleId() != null ? roleTitles.get(inv.getOpenRoleId()) : null,
                            inv.getMessage(),
                            inv.getStatus(),
                            inv.getExpiresAt(),
                            inv.getCreatedAt(),
                            inv.getUpdatedAt()
                    );
                })
                .toList();
    }
}
