package com.rally.meeting.controller;

import com.rally.meeting.dto.CreateMeetingRequest;
import com.rally.meeting.dto.JoinMeetingResponse;
import com.rally.meeting.dto.MeetingResponse;
import com.rally.meeting.dto.RallyMeetingsResponse;
import com.rally.meeting.service.MeetingService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Meetings", description = "Member-only Rally Meet video/audio lifecycle and LiveKit tokens")
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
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
}
