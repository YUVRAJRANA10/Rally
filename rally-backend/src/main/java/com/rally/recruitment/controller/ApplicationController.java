package com.rally.recruitment.controller;

import com.rally.recruitment.domain.ApplicationStatus;
import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.service.ApplicationService;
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
@Tag(name = "Applications", description = "Recruitment application submission and review endpoints")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping("/api/v1/rallies/{rallyId}/applications")
    @Operation(summary = "Submit an application to join a rally")
    public ResponseEntity<ApplicationResponse> submitApplication(
            @PathVariable UUID rallyId,
            @Valid @RequestBody(required = false) SubmitApplicationRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(applicationService.submitApplication(rallyId, currentUserId, request));
    }

    @GetMapping("/api/v1/rallies/{rallyId}/applications")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "List applications for a rally (owner only)")
    public ResponseEntity<List<ApplicationResponse>> listRallyApplications(
            @PathVariable UUID rallyId,
            @RequestParam(required = false) ApplicationStatus status) {
        return ResponseEntity.ok(applicationService.listRallyApplications(rallyId, status));
    }

    @GetMapping("/api/v1/rallies/{rallyId}/applications/{applicationId}")
    @Operation(summary = "View a specific application (owner or applicant)")
    public ResponseEntity<ApplicationResponse> getApplication(
            @PathVariable UUID rallyId,
            @PathVariable UUID applicationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(applicationService.getApplication(rallyId, applicationId, currentUserId));
    }

    @PatchMapping("/api/v1/rallies/{rallyId}/applications/{applicationId}/accept")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Accept a pending application (owner only)")
    public ResponseEntity<ApplicationResponse> acceptApplication(
            @PathVariable UUID rallyId,
            @PathVariable UUID applicationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(applicationService.acceptApplication(rallyId, applicationId, currentUserId));
    }

    @PatchMapping("/api/v1/rallies/{rallyId}/applications/{applicationId}/reject")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Reject a pending application (owner only)")
    public ResponseEntity<ApplicationResponse> rejectApplication(
            @PathVariable UUID rallyId,
            @PathVariable UUID applicationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(applicationService.rejectApplication(rallyId, applicationId, currentUserId));
    }

    @DeleteMapping("/api/v1/rallies/{rallyId}/applications/{applicationId}")
    @Operation(summary = "Withdraw a pending application (applicant only)")
    public ResponseEntity<Void> withdrawApplication(
            @PathVariable UUID rallyId,
            @PathVariable UUID applicationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        applicationService.withdrawApplication(rallyId, applicationId, currentUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/users/me/applications")
    @Operation(summary = "List applications submitted by the current user")
    public ResponseEntity<List<ApplicationResponse>> getMyApplications() {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(applicationService.getMyApplications(currentUserId));
    }
}
