package com.rally.meeting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.dto.MemberResponse;
import com.rally.membership.domain.MemberRole;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.meeting.domain.Meeting;
import com.rally.meeting.dto.CreateMeetingRequest;
import com.rally.meeting.dto.JoinMeetingResponse;
import com.rally.meeting.repository.MeetingRepository;
import com.rally.meeting.service.LiveKitConfigProperties;
import com.rally.meeting.service.LiveKitRoomClient;
import com.rally.meeting.service.LiveKitTokenService;
import com.rally.meeting.service.MeetingRealtimePublisher;
import com.rally.meeting.service.MeetingService;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.service.RallyService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.ServiceUnavailableException;
import com.rally.workspace.service.ActivityService;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MeetingServiceTest {

    @Mock
    private MeetingRepository meetingRepository;
    @Mock
    private RallyService rallyService;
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
    private LiveKitRoomClient liveKitRoomClient;
    @Mock
    private MeetingRealtimePublisher realtimePublisher;
    @Mock
    private DiscordWebhookService discordWebhookService;

    private LiveKitConfigProperties config;
    private MeetingService meetingService;

    @BeforeEach
    void setUp() {
        config = new LiveKitConfigProperties(
                "wss://rally.livekit.cloud",
                "APIkeyTest",
                "rally-test-livekit-secret-key-at-least-32-bytes",
                3600,
                300
        );
        LiveKitTokenService tokenService = new LiveKitTokenService(config, new ObjectMapper());
        meetingService = new MeetingService(
                meetingRepository,
                rallyService,
                membershipService,
                rallyAuthorizationService,
                profileService,
                notificationService,
                activityService,
                config,
                tokenService,
                liveKitRoomClient,
                realtimePublisher,
                discordWebhookService
        );
    }

    @Test
    @DisplayName("Should start meeting, create LiveKit room, notify teammates, and return join token")
    void startMeetingHappyPath() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID teammateId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();

        when(rallyService.lockRallyForMeeting(rallyId))
                .thenReturn(new RallyService.RallyMeetingContext(rallyId, ownerId, "Atlas", RallyStatus.ACTIVE));
        when(membershipService.isActiveMember(rallyId, ownerId)).thenReturn(true);
        when(meetingRepository.findActiveByRallyIdForUpdate(rallyId)).thenReturn(Optional.empty());
        when(meetingRepository.saveAndFlush(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", meetingId);
            ReflectionTestUtils.setField(m, "startedAt", Instant.now());
            return m;
        });
        when(profileService.getIdentitySummary(ownerId))
                .thenReturn(new ProfileService.IdentityProfileSummary("Yuvraj", "yuvraj"));
        when(profileService.getIdentitySummariesByUserIds(any()))
                .thenReturn(Map.of(ownerId, new ProfileService.IdentityProfileSummary("Yuvraj", "yuvraj")));
        when(membershipService.getActiveMembers(rallyId)).thenReturn(List.of(
                new MemberResponse(ownerId, "Yuvraj", "yuvraj", MemberRole.OWNER, Instant.now()),
                new MemberResponse(teammateId, "Maya", "maya", MemberRole.MEMBER, Instant.now())
        ));

        JoinMeetingResponse res = meetingService.startMeeting(rallyId, ownerId, new CreateMeetingRequest("  Sprint Sync "));

        assertThat(res.livekitUrl()).isEqualTo("wss://rally.livekit.cloud");
        assertThat(res.livekitToken()).isNotBlank();
        assertThat(res.meeting().title()).isEqualTo("Sprint Sync");
        assertThat(res.canManage()).isTrue();

        verify(liveKitRoomClient).createRoom(res.meeting().livekitRoom(), 300);
        verify(activityService).recordEvent(eq(rallyId), eq(ownerId), eq("MEETING_STARTED"), anyString(), any());
        verify(notificationService).createNotification(
                eq(teammateId), eq(rallyId), eq(NotificationType.MEETING_STARTED), anyString(), anyString(), any());
        verify(notificationService, never()).createNotification(
                eq(ownerId), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Should reject startMeeting when LiveKit room creation fails before recording activity")
    void startMeetingPropagatesLiveKitFailure() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        when(rallyService.lockRallyForMeeting(rallyId))
                .thenReturn(new RallyService.RallyMeetingContext(rallyId, ownerId, "Atlas", RallyStatus.ACTIVE));
        when(membershipService.isActiveMember(rallyId, ownerId)).thenReturn(true);
        when(meetingRepository.findActiveByRallyIdForUpdate(rallyId)).thenReturn(Optional.empty());
        when(meetingRepository.saveAndFlush(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", UUID.randomUUID());
            ReflectionTestUtils.setField(m, "startedAt", Instant.now());
            return m;
        });
        doThrow(new ServiceUnavailableException("LiveKit down", "LIVEKIT_UNAVAILABLE"))
                .when(liveKitRoomClient).createRoom(anyString(), anyInt());

        assertThatThrownBy(() -> meetingService.startMeeting(rallyId, ownerId, null))
                .isInstanceOf(ServiceUnavailableException.class);
        verify(notificationService, never()).createNotification(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Should enforce single active meeting, cancelled rally check, host/owner end guard, and self-kick guard")
    void enforcesLifecycleAndPermissions() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID starterId = UUID.randomUUID();
        UUID bystanderId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();

        // Cancelled rally rejected
        when(rallyService.lockRallyForMeeting(rallyId))
                .thenReturn(new RallyService.RallyMeetingContext(rallyId, ownerId, "Atlas", RallyStatus.CANCELLED));
        when(membershipService.isActiveMember(rallyId, ownerId)).thenReturn(true);
        assertThatThrownBy(() -> meetingService.startMeeting(rallyId, ownerId, null))
                .isInstanceOf(ConflictException.class);

        // Existing active meeting rejected
        when(rallyService.lockRallyForMeeting(rallyId))
                .thenReturn(new RallyService.RallyMeetingContext(rallyId, ownerId, "Atlas", RallyStatus.ACTIVE));
        Meeting existing = new Meeting(rallyId, starterId, "rally-" + rallyId + "-1", "Sync");
        ReflectionTestUtils.setField(existing, "id", meetingId);
        when(meetingRepository.findActiveByRallyIdForUpdate(rallyId)).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> meetingService.startMeeting(rallyId, ownerId, null))
                .isInstanceOf(ConflictException.class);

        // Non-creator regular member cannot end meeting
        when(meetingRepository.findByIdForUpdate(meetingId)).thenReturn(Optional.of(existing));
        when(membershipService.isActiveMember(rallyId, bystanderId)).thenReturn(true);
        when(rallyAuthorizationService.isOwner(rallyId, bystanderId)).thenReturn(false);
        assertThatThrownBy(() -> meetingService.endMeeting(meetingId, bystanderId))
                .isInstanceOf(ForbiddenException.class);

        // Starter cannot remove themselves
        when(meetingRepository.findById(meetingId)).thenReturn(Optional.of(existing));
        when(membershipService.isActiveMember(rallyId, starterId)).thenReturn(true);
        when(rallyAuthorizationService.isOwner(rallyId, starterId)).thenReturn(false);
        assertThatThrownBy(() -> meetingService.removeParticipant(meetingId, starterId, starterId))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Should mark empty meeting countdown, cancel when a participant joins, and auto-close once expired")
    void autoClosesEmptyMeetingAfterGracePeriod() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();
        String roomName = "rally-" + rallyId + "-auto";

        Meeting meeting = new Meeting(rallyId, ownerId, roomName, "Sprint Sync");
        ReflectionTestUtils.setField(meeting, "id", meetingId);
        ReflectionTestUtils.setField(meeting, "startedAt", Instant.now().minusSeconds(120));

        when(meetingRepository.findByIdForUpdate(meetingId)).thenReturn(Optional.of(meeting));
        when(meetingRepository.saveAndFlush(any(Meeting.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileService.getIdentitySummariesByUserIds(any()))
                .thenReturn(Map.of(ownerId, new ProfileService.IdentityProfileSummary("Yuvraj", "yuvraj")));

        // 1. LiveKit unavailable -> skip closing to avoid false positives
        when(liveKitRoomClient.inspectRoom(roomName)).thenReturn(null);
        when(liveKitRoomClient.listParticipants(roomName))
                .thenThrow(new ServiceUnavailableException("Timeout", "LIVEKIT_UNAVAILABLE"));
        assertThat(meetingService.reconcileMeetingPresence(meetingId)).isFalse();
        assertThat(meeting.isActive()).isTrue();
        assertThat(meeting.getEmptySince()).isNull();

        // 2. LiveKit confirms room exists with 0 participants -> stamps emptySince and emits UPDATED
        when(liveKitRoomClient.inspectRoom(roomName))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(true, 0));
        assertThat(meetingService.reconcileMeetingPresence(meetingId)).isFalse();
        assertThat(meeting.isActive()).isTrue();
        assertThat(meeting.getEmptySince()).isNotNull();

        // 3. A participant joins -> clears emptySince countdown cleanly
        when(liveKitRoomClient.inspectRoom(roomName))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(true, 1));
        assertThat(meetingService.reconcileMeetingPresence(meetingId)).isFalse();
        assertThat(meeting.isActive()).isTrue();
        assertThat(meeting.getEmptySince()).isNull();

        // 4. Empty past configured emptyTimeoutSeconds (300s) -> closes automatically with endedBy = null
        ReflectionTestUtils.setField(meeting, "emptySince", Instant.now().minusSeconds(305));
        when(liveKitRoomClient.inspectRoom(roomName))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(true, 0));
        assertThat(meetingService.reconcileMeetingPresence(meetingId)).isTrue();
        assertThat(meeting.isActive()).isFalse();
        assertThat(meeting.getEndedBy()).isNull();
        assertThat(meeting.getEndedAt()).isNotNull();
        assertThat(meeting.getEmptySince()).isNull();

        verify(liveKitRoomClient).deleteRoom(roomName);
        verify(activityService).recordEvent(
                eq(rallyId), eq(null), eq("MEETING_ENDED"),
                org.mockito.ArgumentMatchers.contains("ended automatically"), any());
        verify(realtimePublisher).publishMeetingStatus(eq(rallyId),
                org.mockito.ArgumentMatchers.argThat(evt -> "ENDED".equals(evt.eventType())));
    }

    @Test
    @DisplayName("Should auto-close immediately if LiveKit reports room already removed")
    void autoClosesImmediatelyWhenLiveKitRoomMissing() {
        UUID rallyId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();
        String roomName = "rally-" + rallyId + "-gone";

        Meeting meeting = new Meeting(rallyId, ownerId, roomName, "Design Review");
        ReflectionTestUtils.setField(meeting, "id", meetingId);
        ReflectionTestUtils.setField(meeting, "startedAt", Instant.now().minusSeconds(40));

        when(meetingRepository.findByIdForUpdate(meetingId)).thenReturn(Optional.of(meeting));
        when(meetingRepository.saveAndFlush(any(Meeting.class))).thenAnswer(inv -> inv.getArgument(0));
        when(profileService.getIdentitySummariesByUserIds(any()))
                .thenReturn(Map.of(ownerId, new ProfileService.IdentityProfileSummary("Yuvraj", "yuvraj")));
        when(liveKitRoomClient.inspectRoom(roomName))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(false, 0));

        assertThat(meetingService.reconcileMeetingPresence(meetingId)).isTrue();
        assertThat(meeting.isActive()).isFalse();
        assertThat(meeting.getEndedBy()).isNull();
    }
}
