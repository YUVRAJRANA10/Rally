package com.rally.recruitment.service;

import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.service.RallyQueryService;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.ApplicationStatus;
import com.rally.recruitment.domain.RallyInviteLink;
import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.InviteLinkPreviewResponse;
import com.rally.recruitment.dto.InviteLinkResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.RallyInviteLinkRepository;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class InviteLinkService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTE_LENGTH = 18;

    private final RallyInviteLinkRepository inviteLinkRepository;
    private final ApplicationRepository applicationRepository;
    private final RallyService rallyService;
    private final RallyQueryService rallyQueryService;
    private final ApplicationService applicationService;

    public InviteLinkService(
            RallyInviteLinkRepository inviteLinkRepository,
            ApplicationRepository applicationRepository,
            RallyService rallyService,
            RallyQueryService rallyQueryService,
            ApplicationService applicationService) {
        this.inviteLinkRepository = inviteLinkRepository;
        this.applicationRepository = applicationRepository;
        this.rallyService = rallyService;
        this.rallyQueryService = rallyQueryService;
        this.applicationService = applicationService;
    }

    @Transactional(readOnly = true)
    public InviteLinkResponse getActiveInviteLink(UUID rallyId) {
        return inviteLinkRepository.findByRallyIdAndActiveTrue(rallyId)
                .map(this::toResponse)
                .orElseGet(() -> InviteLinkResponse.inactive(rallyId));
    }

    @Transactional
    public InviteLinkResponse createOrRotateInviteLink(UUID rallyId, UUID ownerId) {
        Rally rally = rallyService.lockRally(rallyId);
        if (rally.getStatus() == RallyStatus.ARCHIVED || rally.getStatus() == RallyStatus.CANCELLED) {
            throw new ConflictException(
                    "Invite links cannot be created for a " + rally.getStatus().name().toLowerCase() + " rally");
        }

        Instant now = Instant.now();
        inviteLinkRepository.findByRallyIdAndActiveTrue(rallyId).ifPresent(existing -> {
            existing.revoke(now);
            inviteLinkRepository.saveAndFlush(existing);
        });

        RallyInviteLink created = new RallyInviteLink(rallyId, ownerId, generateToken());
        return toResponse(inviteLinkRepository.saveAndFlush(created));
    }

    @Transactional
    public void revokeInviteLink(UUID rallyId) {
        rallyService.lockRally(rallyId);
        inviteLinkRepository.findByRallyIdAndActiveTrue(rallyId).ifPresent(existing -> {
            existing.revoke(Instant.now());
            inviteLinkRepository.saveAndFlush(existing);
        });
    }

    @Transactional(readOnly = true)
    public InviteLinkPreviewResponse previewInviteLink(String rawToken, UUID currentUserId) {
        RallyInviteLink link = resolveActiveLink(rawToken);
        RallyResponse rally = rallyQueryService.getRallyForInviteLink(link.getRallyId(), currentUserId);

        boolean hasPendingApplication = currentUserId != null
                && applicationRepository.existsByRallyIdAndApplicantIdAndStatus(
                        rally.id(), currentUserId, ApplicationStatus.PENDING);

        String cannotApplyReason = resolveCannotApplyReason(rally, hasPendingApplication, Instant.now());

        return new InviteLinkPreviewResponse(
                link.getToken(),
                rally.id(),
                rally.title(),
                rally.description(),
                rally.category(),
                rally.status(),
                rally.recruitmentStatus(),
                rally.maxMembers(),
                rally.currentMemberCount(),
                rally.isPublic(),
                rally.logoUrl(),
                rally.owner(),
                rally.openRoles(),
                rally.isMember(),
                hasPendingApplication,
                cannotApplyReason == null,
                cannotApplyReason
        );
    }

    @Transactional
    public ApplicationResponse applyViaInviteLink(
            String rawToken,
            UUID applicantId,
            SubmitApplicationRequest request) {
        RallyInviteLink link = resolveActiveLink(rawToken);
        return applicationService.submitApplicationViaInviteLink(link.getRallyId(), applicantId, request);
    }

    private RallyInviteLink resolveActiveLink(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            throw new NotFoundException("Invite link is invalid or has been revoked");
        }
        return inviteLinkRepository.findByTokenAndActiveTrue(rawToken.trim())
                .orElseThrow(() -> new NotFoundException("Invite link is invalid or has been revoked"));
    }

    private String resolveCannotApplyReason(
            RallyResponse rally,
            boolean hasPendingApplication,
            Instant now) {
        if (rally.isMember()) {
            return "You are already an active member of this Rally.";
        }
        if (hasPendingApplication) {
            return "Your join request is already pending owner approval.";
        }
        if (rally.status() != RallyStatus.ACTIVE) {
            return "This Rally is no longer active.";
        }
        if (rally.currentMemberCount() >= rally.maxMembers()) {
            return "This team has already reached maximum capacity.";
        }
        if (rally.recruitmentStatus() != RecruitmentStatus.OPEN) {
            return "Recruitment is currently closed for this Rally.";
        }
        if (rally.recruitmentDeadline() != null && !rally.recruitmentDeadline().isAfter(now)) {
            return "The recruitment deadline for this Rally has passed.";
        }
        return null;
    }

    private InviteLinkResponse toResponse(RallyInviteLink link) {
        return new InviteLinkResponse(
                link.isActive(),
                link.getId(),
                link.getRallyId(),
                link.getToken(),
                link.getCreatedAt()
        );
    }

    private static String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
