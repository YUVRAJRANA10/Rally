package com.rally.recruitment.service;

import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.domain.Rally;
import com.rally.rally.service.RallyQueryService;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.Application;
import com.rally.recruitment.domain.ApplicationStatus;
import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.workspace.service.ActivityService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final RallyService rallyService;
    private final RallyQueryService rallyQueryService;
    private final MembershipService membershipService;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ActivityService activityService;
    private final DiscordWebhookService discordWebhookService;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            RallyService rallyService,
            RallyQueryService rallyQueryService,
            MembershipService membershipService,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            NotificationService notificationService,
            ActivityService activityService,
            DiscordWebhookService discordWebhookService) {
        this.applicationRepository = applicationRepository;
        this.rallyService = rallyService;
        this.rallyQueryService = rallyQueryService;
        this.membershipService = membershipService;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.activityService = activityService;
        this.discordWebhookService = discordWebhookService;
    }

    @Transactional
    public ApplicationResponse submitApplication(UUID rallyId, UUID applicantId, SubmitApplicationRequest request) {
        return submitApplicationInternal(rallyId, applicantId, request, false);
    }

    @Transactional
    public ApplicationResponse submitApplicationViaInviteLink(
            UUID rallyId,
            UUID applicantId,
            SubmitApplicationRequest request) {
        return submitApplicationInternal(rallyId, applicantId, request, true);
    }

    private ApplicationResponse submitApplicationInternal(
            UUID rallyId,
            UUID applicantId,
            SubmitApplicationRequest request,
            boolean viaInviteLink) {
        UUID openRoleId = request != null ? request.openRoleId() : null;
        String rawMessage = request != null ? request.message() : null;
        String normalizedMessage = StringUtils.hasText(rawMessage) ? rawMessage.trim() : null;

        Rally rally = rallyService.lockRally(rallyId);

        if (membershipService.isActiveMember(rallyId, applicantId)) {
            throw new ConflictException("You are already an active member of this rally");
        }
        if (!viaInviteLink && !rally.isPublic()) {
            throw new ForbiddenException("Private rallies are invite-only and do not accept applications");
        }

        rallyService.validateRecruitmentOpenAndRole(rally, openRoleId);

        if (applicationRepository.existsByRallyIdAndApplicantIdAndStatus(rallyId, applicantId, ApplicationStatus.PENDING)) {
            throw new ConflictException("You already have a pending application for this rally");
        }

        Application application = new Application(rallyId, applicantId, openRoleId, normalizedMessage);
        try {
            Application saved = applicationRepository.saveAndFlush(application);
            String applicantName = profileService.getDisplayName(applicantId);
            notificationService.createNotification(
                    rally.getOwnerId(),
                    rallyId,
                    NotificationType.APPLICATION_RECEIVED,
                    viaInviteLink
                            ? "Join request via invite link: " + rally.getTitle()
                            : "New application for " + rally.getTitle(),
                    viaInviteLink
                            ? applicantName + " requested to join via your shareable invite link."
                            : applicantName + " applied to join your rally.",
                    Map.of("applicationId", saved.getId().toString(), "applicantId", applicantId.toString())
            );
            String roleTitle = openRoleId != null
                    ? rallyQueryService.getOpenRoleTitlesByIds(Set.of(openRoleId)).get(openRoleId)
                    : null;
            discordWebhookService.notifyApplicationReceived(
                    rallyId,
                    rally.getTitle(),
                    applicantName,
                    roleTitle,
                    viaInviteLink
            );
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("You already have a pending application for this rally");
        }
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> listRallyApplications(UUID rallyId, ApplicationStatus statusFilter) {
        List<Application> applications = statusFilter != null
                ? applicationRepository.findAllByRallyIdAndStatusOrderByCreatedAtDesc(rallyId, statusFilter)
                : applicationRepository.findAllByRallyIdOrderByCreatedAtDesc(rallyId);
        return toResponses(applications);
    }

    @Transactional(readOnly = true)
    public ApplicationResponse getApplication(UUID rallyId, UUID applicationId, UUID currentUserId) {
        Application application = applicationRepository.findByIdAndRallyId(applicationId, rallyId)
                .orElseThrow(() -> new NotFoundException("Application not found: " + applicationId));

        boolean isApplicant = application.getApplicantId().equals(currentUserId);
        if (!isApplicant && !rallyAuthorizationService.isOwner(rallyId, currentUserId)) {
            throw new ForbiddenException("Only the rally owner or the applicant can view this application");
        }

        return toResponse(application);
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> getMyApplications(UUID applicantId) {
        List<Application> applications = applicationRepository.findAllByApplicantIdOrderByCreatedAtDesc(applicantId);
        return toResponses(applications);
    }

    @Transactional
    public ApplicationResponse acceptApplication(UUID rallyId, UUID applicationId, UUID reviewerId) {
        Rally rally = rallyService.lockAndValidateForRecruitment(rallyId, null);

        Application application = applicationRepository.findByIdAndRallyIdForUpdate(applicationId, rallyId)
                .orElseThrow(() -> new NotFoundException("Application not found: " + applicationId));

        application.accept(reviewerId, Instant.now());

        if (membershipService.isActiveMember(rallyId, application.getApplicantId())) {
            throw new ConflictException("Applicant is already an active member of this rally");
        }

        rallyService.claimOpenRoleSlot(rallyId, application.getOpenRoleId());

        Application saved = applicationRepository.saveAndFlush(application);
        membershipService.createMemberMembership(rallyId, saved.getApplicantId(), saved.getOpenRoleId());
        rallyService.incrementMemberCountAndCloseIfFull(rally);
        notificationService.createNotification(
                saved.getApplicantId(),
                rallyId,
                NotificationType.APPLICATION_ACCEPTED,
                "Application accepted: " + rally.getTitle(),
                "Your application was accepted and you are now a member.",
                Map.of("applicationId", saved.getId().toString())
        );
        String memberName = profileService.getDisplayName(saved.getApplicantId());
        activityService.recordEvent(
                rallyId,
                saved.getApplicantId(),
                "MEMBER_JOINED",
                memberName + " joined the rally",
                Map.of("source", "APPLICATION", "applicationId", saved.getId().toString())
        );
        discordWebhookService.notifyMemberJoined(rallyId, rally.getTitle(), memberName, "Application accepted");

        return toResponse(saved);
    }

    @Transactional
    public ApplicationResponse rejectApplication(UUID rallyId, UUID applicationId, UUID reviewerId) {
        Rally rally = rallyService.lockRally(rallyId);

        Application application = applicationRepository.findByIdAndRallyIdForUpdate(applicationId, rallyId)
                .orElseThrow(() -> new NotFoundException("Application not found: " + applicationId));

        application.reject(reviewerId, Instant.now());
        Application saved = applicationRepository.saveAndFlush(application);
        notificationService.createNotification(
                saved.getApplicantId(),
                rallyId,
                NotificationType.APPLICATION_REJECTED,
                "Application update: " + rally.getTitle(),
                "Your application was not accepted.",
                Map.of("applicationId", saved.getId().toString())
        );
        return toResponse(saved);
    }

    @Transactional
    public void withdrawApplication(UUID rallyId, UUID applicationId, UUID currentUserId) {
        rallyService.lockRally(rallyId);

        Application application = applicationRepository.findByIdAndRallyIdForUpdate(applicationId, rallyId)
                .orElseThrow(() -> new NotFoundException("Application not found: " + applicationId));

        if (!application.getApplicantId().equals(currentUserId)) {
            throw new ForbiddenException("Only the applicant can withdraw this application");
        }

        application.withdraw();
        applicationRepository.saveAndFlush(application);
    }

    private ApplicationResponse toResponse(Application application) {
        return toResponses(List.of(application)).get(0);
    }

    private List<ApplicationResponse> toResponses(List<Application> applications) {
        if (applications.isEmpty()) {
            return List.of();
        }

        Set<UUID> rallyIds = new HashSet<>();
        Set<UUID> applicantIds = new HashSet<>();
        Set<UUID> openRoleIds = new HashSet<>();
        for (Application app : applications) {
            rallyIds.add(app.getRallyId());
            applicantIds.add(app.getApplicantId());
            if (app.getOpenRoleId() != null) {
                openRoleIds.add(app.getOpenRoleId());
            }
        }

        Map<UUID, String> rallyTitles = rallyQueryService.getRallyTitlesByIds(rallyIds);
        var identities = profileService.getIdentitySummariesByUserIds(applicantIds);
        Map<UUID, String> roleTitles = openRoleIds.isEmpty()
                ? Map.of()
                : rallyQueryService.getOpenRoleTitlesByIds(openRoleIds);

        return applications.stream()
                .map(app -> {
                    var applicant = identities.get(app.getApplicantId());
                    return new ApplicationResponse(
                            app.getId(),
                            app.getRallyId(),
                            rallyTitles.getOrDefault(app.getRallyId(), "Unknown"),
                            app.getApplicantId(),
                            applicant != null ? applicant.displayName() : "Unknown",
                            applicant != null ? applicant.username() : null,
                            applicant != null ? applicant.avatarUrl() : null,
                            app.getOpenRoleId(),
                            app.getOpenRoleId() != null ? roleTitles.get(app.getOpenRoleId()) : null,
                            app.getMessage(),
                            app.getStatus(),
                            app.getReviewedBy(),
                            app.getReviewedAt(),
                            app.getCreatedAt(),
                            app.getUpdatedAt()
                    );
                })
                .toList();
    }
}
