package com.rally.meeting.service;

import com.rally.integration.service.DiscordWebhookService;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class MeetingService {

    private static final Logger log = LoggerFactory.getLogger(MeetingService.class);
    private static final String DEFAULT_MEETING_TITLE = "Team Sync";
    private static final String EVENT_STARTED = "STARTED";
    private static final String EVENT_UPDATED = "UPDATED";
    private static final String EVENT_ENDED = "ENDED";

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
    private final DiscordWebhookService discordWebhookService;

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
            MeetingRealtimePublisher realtimePublisher,
            DiscordWebhookService discordWebhookService) {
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
        this.discordWebhookService = discordWebhookService;
    }

    @Transactional
    public RallyMeetingsResponse listMeetings(UUID rallyId, UUID currentUserId) {
        boolean isOwner = rallyAuthorizationService.isOwner(rallyId, currentUserId);

        List<MeetingParticipantResponse> liveParticipants = List.of();
        if (liveKitConfig.isConfigured()) {
            Optional<Meeting> activeLocked = meetingRepository.findActiveByRallyIdForUpdate(rallyId);
            if (activeLocked.isPresent()) {
                LivePresenceResult presence = queryLivePresence(activeLocked.get().getLivekitRoom(), true);
                boolean stillActive = reconcileLockedMeetingWithPresence(activeLocked.get(), presence, Instant.now());
                if (stillActive) {
                    liveParticipants = presence.participants().stream()
                            .map(p -> new MeetingParticipantResponse(
                                    p.identity(),
                                    p.name(),
                                    p.state(),
                                    p.audioMuted(),
                                    p.videoEnabled(),
                                    p.joinedAt()
                            ))
                            .toList();
                }
            }
        }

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
        publishAfterCommit(rallyId, new MeetingStatusEvent(EVENT_STARTED, rallyId, response));
        discordWebhookService.notifyMeetingStarted(
                rallyId,
                rally.title(),
                normalizedTitle,
                creatorIdentity.displayName()
        );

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

    @Transactional
    public JoinMeetingResponse joinMeeting(UUID meetingId, UUID currentUserId) {
        requireLiveKitConfigured();

        Meeting meeting = meetingRepository.findByIdForUpdate(meetingId)
                .orElseThrow(() -> new NotFoundException("Meeting not found: " + meetingId));

        if (!membershipService.isActiveMember(meeting.getRallyId(), currentUserId)) {
            throw new ForbiddenException("Only active rally members can join this meeting");
        }
        if (!meeting.isActive()) {
            throw new ConflictException("This meeting has already ended");
        }

        if (meeting.getEmptySince() != null) {
            meeting.clearEmptySince();
            meeting = meetingRepository.saveAndFlush(meeting);
            MeetingResponse updated = toSingleResponse(meeting, currentUserId,
                    rallyAuthorizationService.isOwner(meeting.getRallyId(), currentUserId));
            publishAfterCommit(meeting.getRallyId(), new MeetingStatusEvent(EVENT_UPDATED, meeting.getRallyId(), updated));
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
        publishAfterCommit(saved.getRallyId(), new MeetingStatusEvent(EVENT_ENDED, saved.getRallyId(), response));
        return response;
    }

    @Transactional
    public MeetingResponse syncMeetingPresence(UUID meetingId, UUID currentUserId) {
        Meeting meeting = meetingRepository.findByIdForUpdate(meetingId)
                .orElseThrow(() -> new NotFoundException("Meeting not found: " + meetingId));

        if (!membershipService.isActiveMember(meeting.getRallyId(), currentUserId)) {
            throw new ForbiddenException("Only active rally members can sync this meeting");
        }

        boolean isOwner = rallyAuthorizationService.isOwner(meeting.getRallyId(), currentUserId);
        if (meeting.isActive() && liveKitConfig.isConfigured()) {
            LivePresenceResult presence = queryLivePresence(meeting.getLivekitRoom(), false);
            reconcileLockedMeetingWithPresence(meeting, presence, Instant.now());
        }

        return toSingleResponse(meeting, currentUserId, isOwner);
    }

    @Transactional(readOnly = true)
    public List<UUID> findActiveMeetingIds() {
        return meetingRepository.findAllByActiveTrue().stream()
                .map(Meeting::getId)
                .toList();
    }

    @Transactional
    public boolean reconcileMeetingPresence(UUID meetingId) {
        if (!liveKitConfig.isConfigured()) {
            return false;
        }
        Optional<Meeting> meetingOpt = meetingRepository.findByIdForUpdate(meetingId);
        if (meetingOpt.isEmpty()) {
            return false;
        }
        Meeting meeting = meetingOpt.get();
        if (!meeting.isActive()) {
            return false;
        }
        LivePresenceResult presence = queryLivePresence(meeting.getLivekitRoom(), false);
        return !reconcileLockedMeetingWithPresence(meeting, presence, Instant.now());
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
        boolean canManage = currentUserId != null && (isOwner || meeting.getCreatedBy().equals(currentUserId));
        Instant emptySince = meeting.isActive() ? meeting.getEmptySince() : null;
        Instant autoCloseAt = emptySince != null
                ? emptySince.plusSeconds(liveKitConfig.getEmptyTimeoutSeconds())
                : null;

        return new MeetingResponse(
                meeting.getId(),
                meeting.getRallyId(),
                meeting.getCreatedBy(),
                starter != null ? starter.displayName() : "Unknown",
                starter != null ? starter.username() : null,
                starter != null ? starter.avatarUrl() : null,
                meeting.getEndedBy(),
                ender != null ? ender.displayName() : null,
                ender != null ? ender.username() : null,
                ender != null ? ender.avatarUrl() : null,
                meeting.getLivekitRoom(),
                meeting.getTitle(),
                meeting.getStartedAt(),
                meeting.getEndedAt(),
                meeting.isActive(),
                canManage,
                emptySince,
                autoCloseAt
        );
    }

    private LivePresenceResult queryLivePresence(String roomName, boolean fetchParticipantsList) {
        LiveKitRoomClient.LiveKitRoomSnapshot snapshot = liveKitRoomClient.inspectRoom(roomName);
        List<LiveKitRoomClient.LiveKitParticipantInfo> participants = List.of();
        boolean participantsKnown = false;

        if (fetchParticipantsList || snapshot == null) {
            try {
                participants = liveKitRoomClient.listParticipants(roomName);
                participantsKnown = true;
            } catch (Exception ex) {
                log.debug("Could not query live LiveKit participants for room {}: {}", roomName, ex.getMessage());
            }
        }

        if (snapshot != null && !snapshot.exists()) {
            return new LivePresenceResult(false, true, 0, List.of());
        }

        if (snapshot != null && snapshot.exists()) {
            int count = participantsKnown
                    ? Math.max(snapshot.numParticipants(), participants.size())
                    : snapshot.numParticipants();
            return new LivePresenceResult(true, false, count, participants);
        }

        if (participantsKnown) {
            return new LivePresenceResult(true, false, participants.size(), participants);
        }

        return new LivePresenceResult(false, false, 0, List.of());
    }

    /**
     * @return {@code true} if the meeting remains active after reconciliation, {@code false} if it was closed.
     */
    private boolean reconcileLockedMeetingWithPresence(
            Meeting meeting,
            LivePresenceResult presence,
            Instant now) {
        if (!meeting.isActive()) {
            return false;
        }
        if (presence.roomMissing()) {
            autoCloseEmptyMeeting(meeting, now);
            return false;
        }
        if (!presence.verified()) {
            return true;
        }
        if (presence.participantCount() > 0) {
            if (meeting.getEmptySince() != null) {
                meeting.clearEmptySince();
                Meeting saved = meetingRepository.saveAndFlush(meeting);
                publishAfterCommit(
                        saved.getRallyId(),
                        new MeetingStatusEvent(EVENT_UPDATED, saved.getRallyId(), toSystemResponse(saved))
                );
            }
            return true;
        }

        if (meeting.getEmptySince() == null) {
            meeting.markEmptyIfUnset(now);
            Meeting saved = meetingRepository.saveAndFlush(meeting);
            publishAfterCommit(
                    saved.getRallyId(),
                    new MeetingStatusEvent(EVENT_UPDATED, saved.getRallyId(), toSystemResponse(saved))
            );
            return true;
        }

        Instant deadline = meeting.getEmptySince().plusSeconds(liveKitConfig.getEmptyTimeoutSeconds());
        if (!now.isBefore(deadline)) {
            autoCloseEmptyMeeting(meeting, now);
            return false;
        }
        return true;
    }

    private void autoCloseEmptyMeeting(Meeting meeting, Instant now) {
        meeting.end(null, now);
        Meeting saved = meetingRepository.saveAndFlush(meeting);

        if (liveKitConfig.isConfigured()) {
            try {
                liveKitRoomClient.deleteRoom(saved.getLivekitRoom());
            } catch (Exception ex) {
                log.debug("Best-effort LiveKit room deletion during auto-close failed for {}: {}",
                        saved.getLivekitRoom(), ex.getMessage());
            }
        }

        String label = StringUtils.hasText(saved.getTitle()) ? saved.getTitle() : DEFAULT_MEETING_TITLE;
        activityService.recordEvent(
                saved.getRallyId(),
                null,
                "MEETING_ENDED",
                "Meeting \"" + label + "\" ended automatically because no one was in the call",
                Map.of("meetingId", saved.getId().toString(), "title", label, "autoClosed", true)
        );

        MeetingResponse response = toSystemResponse(saved);
        publishAfterCommit(saved.getRallyId(), new MeetingStatusEvent(EVENT_ENDED, saved.getRallyId(), response));
    }

    private MeetingResponse toSystemResponse(Meeting meeting) {
        return toSingleResponse(meeting, null, false);
    }

    private record LivePresenceResult(
            boolean verified,
            boolean roomMissing,
            int participantCount,
            List<LiveKitRoomClient.LiveKitParticipantInfo> participants
    ) {
    }
}
