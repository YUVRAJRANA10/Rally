package com.rally.recruitment.controller;

import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.InviteLinkPreviewResponse;
import com.rally.recruitment.dto.InviteLinkResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.service.InviteLinkService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Tag(name = "Invite Links", description = "Shareable Rally invitation links and join-request endpoints")
public class InviteLinkController {

    private final InviteLinkService inviteLinkService;

    public InviteLinkController(InviteLinkService inviteLinkService) {
        this.inviteLinkService = inviteLinkService;
    }

    @GetMapping("/api/v1/rallies/{rallyId}/invite-link")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Get active shareable invite link for a rally (owner only)")
    public ResponseEntity<InviteLinkResponse> getActiveInviteLink(@PathVariable UUID rallyId) {
        return ResponseEntity.ok(inviteLinkService.getActiveInviteLink(rallyId));
    }

    @PostMapping("/api/v1/rallies/{rallyId}/invite-link")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Create or rotate a shareable invite link for a rally (owner only)")
    public ResponseEntity<InviteLinkResponse> createOrRotateInviteLink(@PathVariable UUID rallyId) {
        UUID ownerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inviteLinkService.createOrRotateInviteLink(rallyId, ownerId));
    }

    @DeleteMapping("/api/v1/rallies/{rallyId}/invite-link")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Revoke the active shareable invite link for a rally (owner only)")
    public ResponseEntity<Void> revokeInviteLink(@PathVariable UUID rallyId) {
        inviteLinkService.revokeInviteLink(rallyId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/invite-links/{token}")
    @Operation(summary = "Preview a rally from a shareable invite link")
    public ResponseEntity<InviteLinkPreviewResponse> previewInviteLink(@PathVariable String token) {
        UUID currentUserId = SecurityUtils.getOptionalCurrentUserId().orElse(null);
        return ResponseEntity.ok(inviteLinkService.previewInviteLink(token, currentUserId));
    }

    @PostMapping("/api/v1/invite-links/{token}/apply")
    @Operation(summary = "Submit an owner-approved join request via shareable invite link")
    public ResponseEntity<ApplicationResponse> applyViaInviteLink(
            @PathVariable String token,
            @Valid @RequestBody(required = false) SubmitApplicationRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inviteLinkService.applyViaInviteLink(token, currentUserId, request));
    }
}
