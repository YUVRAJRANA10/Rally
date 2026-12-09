package com.rally.recruitment.controller;

import com.rally.recruitment.domain.InvitationStatus;
import com.rally.recruitment.dto.InvitationResponse;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.service.InvitationService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Invitations", description = "Rally invitation and response endpoints")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @PostMapping("/api/v1/rallies/{rallyId}/invitations")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Send an invitation to join a rally (owner only)")
    public ResponseEntity<InvitationResponse> sendInvitation(
            @PathVariable UUID rallyId,
            @Valid @RequestBody SendInvitationRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invitationService.sendInvitation(rallyId, currentUserId, request));
    }

    @GetMapping("/api/v1/rallies/{rallyId}/invitations")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "List invitations for a rally (owner only)")
    public ResponseEntity<List<InvitationResponse>> listRallyInvitations(
            @PathVariable UUID rallyId,
            @RequestParam(required = false) InvitationStatus status) {
        return ResponseEntity.ok(invitationService.listRallyInvitations(rallyId, status));
    }

    @DeleteMapping("/api/v1/rallies/{rallyId}/invitations/{invitationId}")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Cancel a pending invitation (owner only)")
    public ResponseEntity<Void> cancelInvitation(
            @PathVariable UUID rallyId,
            @PathVariable UUID invitationId) {
        invitationService.cancelInvitation(rallyId, invitationId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/api/v1/invitations/{invitationId}/accept")
    @Operation(summary = "Accept a pending invitation (invitee only)")
    public ResponseEntity<InvitationResponse> acceptInvitation(@PathVariable UUID invitationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(invitationService.acceptInvitation(invitationId, currentUserId));
    }

    @PatchMapping("/api/v1/invitations/{invitationId}/decline")
    @Operation(summary = "Decline a pending invitation (invitee only)")
    public ResponseEntity<InvitationResponse> declineInvitation(@PathVariable UUID invitationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(invitationService.declineInvitation(invitationId, currentUserId));
    }

    @GetMapping("/api/v1/users/me/invitations")
    @Operation(summary = "List invitations received by the current user")
    public ResponseEntity<List<InvitationResponse>> getMyInvitations(
            @RequestParam(required = false) InvitationStatus status) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(invitationService.getMyInvitations(currentUserId, status));
    }
}
