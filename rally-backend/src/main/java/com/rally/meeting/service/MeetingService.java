package com.rally.meeting.service;

import com.rally.membership.dto.MemberResponse;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.meeting.domain.Meeting;
import com.rally.meeting.dto.CreateMeetingRequest;
import com.rally.meeting.dto.JoinMeetingResponse;
import com.rally.meeting.dto.MeetingParticipantResponse;
import com.rally.meeting.dto.MeetingResponse;
import com.rally.meeting.dto.MeetingStatusEvent;
import com.rally.meeting.dto.RallyMeetingsResponse;
import com.rally.meeting.repository.MeetingRepository;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.service.RallyService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.exception.ServiceUnavailableException;
import com.rally.workspace.service.ActivityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class MeetingService {

    private static final Logger log = LoggerFactory.getLogger(MeetingService.class);
    private static final String DEFAULT_MEETING_TITLE = "Team Sync";

    private final MeetingRepository meetingRepository;
    private final RallyService rallyService;
    private final MembershipService membershipService;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ActivityService activityService;
    private final LiveKitConfigProperties liveKitConfig;
    private final LiveKitTokenService liveKitTokenService;
    private final LiveKitRoomClient liveKitRoomClient;
    private final MeetingRealtimePublisher realtimePublisher;

    public MeetingService(
            MeetingRepository meetingRepository,
            RallyService rallyService,
            MembershipService membershipService,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            NotificationService notificationService,
            ActivityService activityService,
            LiveKitConfigProperties liveKitConfig,
            LiveKitTokenService liveKitTokenService,
            LiveKitRoomClient liveKitRoomClient,
            MeetingRealtimePublisher realtimePublisher) {
        this.meetingRepository = meetingRepository;
        this.rallyService = rallyService;
        this.membershipService = membershipService;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.activityService = activityService;
        this.liveKitConfig = liveKitConfig;
        this.liveKitTokenService = liveKitTokenService;
        this.liveKitRoomClient = liveKitRoomClient;
        this.realtimePublisher = realtimePublisher;
    }

    @Transactional(readOnly = true)
    public RallyMeetingsResponse listMeetings(UUID rallyId, UUID currentUserId) {
        boolean isOwner = rallyAuthorizationService.isOwner(rallyId, currentUserId);
        List<Meeting> meetings = meetingRepository.findAllByRallyIdOrderByStartedAtDesc(rallyId);

        Set<UUID> userIds = new HashSet<>();
        for (Meeting m : meetings) {
            userIds.add(m.getCreatedBy());
            if (m.getEndedBy() != null) {
                userIds.add(m.getEndedBy());
            }
        }
        Map<UUID, ProfileService.IdentityProfileSummary> identities = userIds.isEmpty()
                ? Map.of()
                : profileService.getIdentitySummariesByUserIds(userIds);

        List<MeetingResponse> responses = meetings.stream()
                .map(m -> toResponse(m, identities, currentUserId, isOwner))
                .toList();

        MeetingResponse activeMeeting = responses.stream()
                .filter(MeetingResponse::isActive)
                .findFirst()
                .orElse(null);

        List<MeetingParticipantResponse> liveParticipants = List.of();
        if (activeMeeting != null && liveKitConfig.isConfigured()) {
            try {
                liveParticipants = liveKitRoomClient.listParticipants(activeMeeting.livekitRoom()).stream()
                        .map(p -> new MeetingParticipantResponse(
                                p.identity(),
                                p.name(),
                                p.state(),
                                p.audioMuted(),
                                p.videoEnabled(),
                                p.joinedAt()
                        ))
                        .toList();
            } catch (Exception ex) {
                log.debug("Could not query live LiveKit participants for room {}: {}",
                        activeMeeting.livekitRoom(), ex.getMessage());
            }
        }

        return new RallyMeetingsResponse(
                liveKitConfig.isConfigured(),
                activeMeeting,
                liveParticipants,
                responses
        );
    }

    @Transactional
    public JoinMeetingResponse startMeeting(UUID rallyId, UUID creatorId, CreateMeetingRequest request) {
        requireLiveKitConfigured();

        RallyService.RallyMeetingContext rally = rallyService.lockRallyForMeeting(rallyId);
        if (!membershipService.isActiveMember(rallyId, creatorId)) {
            throw new ForbiddenException("Only active rally members can start a meeting");
        }
        if (rally.status() == RallyStatus.CANCELLED || rally.status() == RallyStatus.ARCHIVED) {
            throw new ConflictException("Cannot start meetings for a " + rally.status() + " rally");
        }

        if (meetingRepository.findActiveByRallyIdForUpdate(rallyId).isPresent()) {
            throw new ConflictException("A meeting is already active in this rally");
        }

        String normalizedTitle = (request != null && StringUtils.hasText(request.title()))
                ? request.title().trim()
                : DEFAULT_MEETING_TITLE;
        String roomName = "rally-" + rallyId + "-" + UUID.randomUUID();

        Meeting saved;
        try {
            saved = meetingRepository.saveAndFlush(new Meeting(rallyId, creatorId, roomName, normalizedTitle));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("A meeting is already active in this rally");
        }

        // Create the LiveKit room before commit so provider failures roll back the meeting row cleanly.
        liveKitRoomClient.createRoom(saved.getLivekitRoom(), liveKitConfig.getEmptyTimeoutSeconds());

        boolean isOwner = rally.ownerId().equals(creatorId);
        var creatorIdentity = profileService.getIdentitySummary(creatorId);

        activityService.recordEvent(
                rallyId,
                creatorId,
                "MEETING_STARTED",
                creatorIdentity.displayName() + " started meeting \"" + normalizedTitle + "\"",
                Map.of("meetingId", saved.getId().toString(), "title", normalizedTitle)
        );

        List<MemberResponse> activeMembers = membershipService.getActiveMembers(rallyId);
        for (MemberResponse member : activeMembers) {
            if (!member.userId().equals(creatorId)) {
                notificationService.createNotification(
                        member.userId(),
                        rallyId,
                        NotificationType.MEETING_STARTED,
                        "Meeting started in " + rally.title(),
                        creatorIdentity.displayName() + " started \"" + normalizedTitle + "\".",
                        Map.of("meetingId", saved.getId().toString(), "title", normalizedTitle)
                );
            }
        }

        MeetingResponse response = toSingleResponse(saved, creatorId, isOwner);
        publishAfterCommit(rallyId, new MeetingStatusEvent("STARTED", rallyId, response));

        LiveKitTokenService.IssuedParticipantToken issued = liveKitTokenService.createParticipantToken(
                saved.getLivekitRoom(),
                creatorId,
                creatorIdentity.displayName(),
                creatorIdentity.username(),
                isOwner
        );

        return new JoinMeetingResponse(
                response,
                liveKitConfig.getClientWsUrl(),
                issued.token(),
                issued.expiresAt(),
                true
        );
    }

    @Transactional(readOnly = true)
    public JoinMeetingResponse joinMeeting(UUID meetingId, UUID currentUserId) {
        requireLiveKitConfigured();

        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new NotFoundException("Meeting not found: " + meetingId));

        if (!membershipService.isActiveMember(meeting.getRallyId(), currentUserId)) {
            throw new ForbiddenException("Only active rally members can join this meeting");
        }
        if (!meeting.isActive()) {
            throw new ConflictException("This meeting has already ended");
        }

        boolean isOwner = rallyAuthorizationService.isOwner(meeting.getRallyId(), currentUserId);
        var joinerIdentity = profileService.getIdentitySummary(currentUserId);
        MeetingResponse response = toSingleResponse(meeting, currentUserId, isOwner);

        LiveKitTokenService.IssuedParticipantToken issued = liveKitTokenService.createParticipantToken(
                meeting.getLivekitRoom(),
                currentUserId,
                joinerIdentity.displayName(),
                joinerIdentity.username(),
                isOwner
        );

        return new JoinMeetingResponse(
                response,
                liveKitConfig.getClientWsUrl(),
                issued.token(),
                issued.expiresAt(),
                response.canManage()
        );
    }

    @Transactional
    public MeetingResponse endMeeting(UUID meetingId, UUID currentUserId) {
        Meeting meeting = meetingRepository.findByIdForUpdate(meetingId)
                .orElseThrow(() -> new NotFoundException("Meeting not found: " + meetingId));

        if (!membershipService.isActiveMember(meeting.getRallyId(), currentUserId)) {
            throw new ForbiddenException("Only active rally members can manage this meeting");
        }

        boolean isOwner = rallyAuthorizationService.isOwner(meeting.getRallyId(), currentUserId);
        boolean isCreator = meeting.getCreatedBy().equals(currentUserId);
        if (!isOwner && !isCreator) {
            throw new ForbiddenException("Only the meeting creator or rally owner can end this meeting");
        }
        if (!meeting.isActive()) {
            throw new ConflictException("Meeting has already ended");
        }

        meeting.end(currentUserId, Instant.now());
        Meeting saved = meetingRepository.saveAndFlush(meeting);

        if (liveKitConfig.isConfigured()) {
            try {
                liveKitRoomClient.deleteRoom(saved.getLivekitRoom());
            } catch (Exception ex) {
                log.warn("Best-effort LiveKit room deletion failed for {}: {}",
                        saved.getLivekitRoom(), ex.getMessage());
            }
        }

        var actorIdentity = profileService.getIdentitySummary(currentUserId);
        String label = StringUtils.hasText(saved.getTitle()) ? saved.getTitle() : DEFAULT_MEETING_TITLE;
        activityService.recordEvent(
                saved.getRallyId(),
                currentUserId,
                "MEETING_ENDED",
                actorIdentity.displayName() + " ended meeting \"" + label + "\"",
                Map.of("meetingId", saved.getId().toString(), "title", label)
        );

        MeetingResponse response = toSingleResponse(saved, currentUserId, isOwner);
        publishAfterCommit(saved.getRallyId(), new MeetingStatusEvent("ENDED", saved.getRallyId(), response));
        return response;
    }

    @Transactional(readOnly = true)
    public void removeParticipant(UUID meetingId, UUID targetUserId, UUID currentUserId) {
        requireLiveKitConfigured();

        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new NotFoundException("Meeting not found: " + meetingId));

        if (!membershipService.isActiveMember(meeting.getRallyId(), currentUserId)) {
            throw new ForbiddenException("Only active rally members can manage participants");
        }

        boolean isOwner = rallyAuthorizationService.isOwner(meeting.getRallyId(), currentUserId);
        boolean isCreator = meeting.getCreatedBy().equals(currentUserId);
        if (!isOwner && !isCreator) {
            throw new ForbiddenException("Only the meeting creator or rally owner can remove participants");
        }
        if (!meeting.isActive()) {
            throw new ConflictException("Cannot remove participants from an ended meeting");
        }
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("Use Leave Call to exit the meeting yourself");
        }

        liveKitRoomClient.removeParticipant(meeting.getLivekitRoom(), targetUserId.toString());
    }

    private void requireLiveKitConfigured() {
        if (!liveKitConfig.isConfigured()) {
            throw new ServiceUnavailableException(
                    "LiveKit meeting infrastructure is not configured on this server",
                    "MEETINGS_NOT_CONFIGURED"
            );
        }
    }

    private void publishAfterCommit(UUID rallyId, MeetingStatusEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    realtimePublisher.publishMeetingStatus(rallyId, event);
                }
            });
        } else {
            realtimePublisher.publishMeetingStatus(rallyId, event);
        }
    }

    private MeetingResponse toSingleResponse(Meeting meeting, UUID currentUserId, boolean isOwner) {
        Set<UUID> userIds = new HashSet<>();
        userIds.add(meeting.getCreatedBy());
        if (meeting.getEndedBy() != null) {
            userIds.add(meeting.getEndedBy());
        }
        Map<UUID, ProfileService.IdentityProfileSummary> identities =
                profileService.getIdentitySummariesByUserIds(userIds);
        return toResponse(meeting, identities, currentUserId, isOwner);
    }

    private MeetingResponse toResponse(
            Meeting meeting,
            Map<UUID, ProfileService.IdentityProfileSummary> identities,
            UUID currentUserId,
            boolean isOwner) {
        var starter = identities.get(meeting.getCreatedBy());
        var ender = meeting.getEndedBy() != null ? identities.get(meeting.getEndedBy()) : null;
        boolean canManage = isOwner || meeting.getCreatedBy().equals(currentUserId);

        return new MeetingResponse(
                meeting.getId(),
                meeting.getRallyId(),
                meeting.getCreatedBy(),
                starter != null ? starter.displayName() : "Unknown",
                starter != null ? starter.username() : null,
                meeting.getEndedBy(),
                ender != null ? ender.displayName() : null,
                ender != null ? ender.username() : null,
                meeting.getLivekitRoom(),
                meeting.getTitle(),
                meeting.getStartedAt(),
                meeting.getEndedAt(),
                meeting.isActive(),
                canManage
        );
    }
}
