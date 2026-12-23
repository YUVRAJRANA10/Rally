package com.rally.meeting.controller;

import com.rally.meeting.dto.CreateMeetingRequest;
import com.rally.meeting.dto.CreateScheduledMeetingRequest;
import com.rally.meeting.dto.JoinMeetingResponse;
import com.rally.meeting.dto.MeetingResponse;
import com.rally.meeting.dto.RallyMeetingsResponse;
import com.rally.meeting.dto.ScheduledMeetingResponse;
import com.rally.meeting.service.MeetingService;
import com.rally.meeting.service.ScheduledMeetingService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Meetings", description = "Member-only Rally Meet video/audio lifecycle and LiveKit tokens")
public class MeetingController {

    private final MeetingService meetingService;
    private final ScheduledMeetingService scheduledMeetingService;

    public MeetingController(
            MeetingService meetingService,
            ScheduledMeetingService scheduledMeetingService) {
        this.meetingService = meetingService;
        this.scheduledMeetingService = scheduledMeetingService;
    }

    @GetMapping("/rallies/{rallyId}/meetings")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "List active meeting, live participants, and meeting history for a rally")
    public ResponseEntity<RallyMeetingsResponse> listMeetings(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(meetingService.listMeetings(rallyId, currentUserId));
    }

    @PostMapping("/rallies/{rallyId}/meetings")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Start a meeting in a rally workspace and mint a LiveKit join token")
    public ResponseEntity<JoinMeetingResponse> startMeeting(
            @PathVariable UUID rallyId,
            @Valid @RequestBody(required = false) CreateMeetingRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(meetingService.startMeeting(rallyId, currentUserId, request));
    }

    @PostMapping("/meetings/{meetingId}/join")
    @Operation(summary = "Join an active meeting (or refresh LiveKit token) for an active rally member")
    public ResponseEntity<JoinMeetingResponse> joinMeeting(@PathVariable UUID meetingId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(meetingService.joinMeeting(meetingId, currentUserId));
    }

    @PostMapping("/meetings/{meetingId}/end")
    @Operation(summary = "End an active meeting (meeting creator or rally owner)")
    public ResponseEntity<MeetingResponse> endMeeting(@PathVariable UUID meetingId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(meetingService.endMeeting(meetingId, currentUserId));
    }

    @PostMapping("/meetings/{meetingId}/presence-sync")
    @Operation(summary = "Sync participant presence for an active meeting and auto-close empty expired rooms")
    public ResponseEntity<MeetingResponse> syncMeetingPresence(@PathVariable UUID meetingId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(meetingService.syncMeetingPresence(meetingId, currentUserId));
    }

    @PostMapping("/meetings/{meetingId}/participants/{userId}/remove")
    @Operation(summary = "Remove a participant from an active LiveKit room (meeting creator or rally owner)")
    public ResponseEntity<Void> removeParticipant(
            @PathVariable UUID meetingId,
            @PathVariable UUID userId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        meetingService.removeParticipant(meetingId, userId, currentUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/rallies/{rallyId}/scheduled-meetings")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "List upcoming scheduled meetings for a rally")
    public ResponseEntity<List<ScheduledMeetingResponse>> listScheduledMeetings(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(scheduledMeetingService.listScheduledMeetings(rallyId, currentUserId));
    }

    @PostMapping("/rallies/{rallyId}/scheduled-meetings")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Schedule an upcoming meeting and notify active members by notification, Discord, and email (.ics)")
    public ResponseEntity<ScheduledMeetingResponse> scheduleMeeting(
            @PathVariable UUID rallyId,
            @Valid @RequestBody CreateScheduledMeetingRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(scheduledMeetingService.scheduleMeeting(rallyId, currentUserId, request));
    }

    @PostMapping("/rallies/{rallyId}/scheduled-meetings/{scheduledId}/start")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Start an upcoming scheduled meeting immediately in LiveKit")
    public ResponseEntity<JoinMeetingResponse> startScheduledMeeting(
            @PathVariable UUID rallyId,
            @PathVariable UUID scheduledId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(scheduledMeetingService.startScheduledMeeting(rallyId, scheduledId, currentUserId));
    }

    @DeleteMapping("/rallies/{rallyId}/scheduled-meetings/{scheduledId}")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Cancel an upcoming scheduled meeting (organizer or rally owner)")
    public ResponseEntity<Void> cancelScheduledMeeting(
            @PathVariable UUID rallyId,
            @PathVariable UUID scheduledId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        scheduledMeetingService.cancelScheduledMeeting(rallyId, scheduledId, currentUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/rallies/{rallyId}/scheduled-meetings/{scheduledId}/ics")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Download .ics calendar invite for a scheduled meeting")
    public ResponseEntity<byte[]> downloadScheduledMeetingIcs(
            @PathVariable UUID rallyId,
            @PathVariable UUID scheduledId) {
        ScheduledMeetingService.IcsDownloadPayload payload =
                scheduledMeetingService.buildIcsDownload(rallyId, scheduledId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/calendar; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + payload.filename() + "\"")
                .body(payload.content().getBytes(StandardCharsets.UTF_8));
    }
}
