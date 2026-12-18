package com.rally.rally.controller;

import com.rally.membership.dto.MemberResponse;
import com.rally.membership.service.MembershipService;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.RallySummaryResponse;
import com.rally.rally.dto.TransferOwnershipRequest;
import com.rally.rally.dto.UpdateRallyRequest;
import com.rally.rally.dto.UpdateRallyStatusRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.service.RallyQueryService;
import com.rally.rally.service.RallyService;
import com.rally.shared.pagination.PagedResponse;
import com.rally.shared.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class RallyController {

    private final RallyService rallyService;
    private final RallyQueryService rallyQueryService;
    private final MembershipService membershipService;

    public RallyController(
            RallyService rallyService,
            RallyQueryService rallyQueryService,
            MembershipService membershipService) {
        this.rallyService = rallyService;
        this.rallyQueryService = rallyQueryService;
        this.membershipService = membershipService;
    }

    @GetMapping("/rallies")
    public ResponseEntity<PagedResponse<RallySummaryResponse>> discoverRallies(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RallyCategory category,
            @RequestParam(required = false) RallyStatus status,
            @RequestParam(required = false) RecruitmentStatus recruitmentStatus,
            @RequestParam(required = false) List<Integer> skillIds,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "newest") String sort) {
        return ResponseEntity.ok(rallyQueryService.discover(
                search, category, status, recruitmentStatus, skillIds, page, size, sort));
    }

    @PostMapping("/rallies")
    public ResponseEntity<RallyResponse> createRally(@Valid @RequestBody CreateRallyRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        RallyResponse created = rallyService.createRally(currentUserId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/rallies/{rallyId}")
    public ResponseEntity<RallyResponse> getRally(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getOptionalCurrentUserId().orElse(null);
        return ResponseEntity.ok(rallyQueryService.getRally(rallyId, currentUserId));
    }

    @PutMapping("/rallies/{rallyId}")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    public ResponseEntity<RallyResponse> updateRally(
            @PathVariable UUID rallyId,
            @Valid @RequestBody UpdateRallyRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(rallyService.updateRally(rallyId, currentUserId, request));
    }

    @PatchMapping("/rallies/{rallyId}/status")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    public ResponseEntity<RallyResponse> updateRallyStatus(
            @PathVariable UUID rallyId,
            @Valid @RequestBody UpdateRallyStatusRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(rallyService.updateStatus(rallyId, currentUserId, request));
    }

    @PatchMapping("/rallies/{rallyId}/recruitment")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    public ResponseEntity<RallyResponse> updateRecruitmentStatus(
            @PathVariable UUID rallyId,
            @Valid @RequestBody UpdateRecruitmentStatusRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(rallyService.updateRecruitmentStatus(rallyId, currentUserId, request));
    }

    @GetMapping("/rallies/{rallyId}/members")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    public ResponseEntity<List<MemberResponse>> getMembers(@PathVariable UUID rallyId) {
        return ResponseEntity.ok(membershipService.getActiveMembers(rallyId));
    }

    @DeleteMapping("/rallies/{rallyId}/members/{userId}")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    public ResponseEntity<Void> removeMember(
            @PathVariable UUID rallyId,
            @PathVariable UUID userId) {
        rallyService.removeMember(rallyId, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/rallies/{rallyId}/leave")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    public ResponseEntity<Void> leaveRally(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        rallyService.leaveRally(rallyId, currentUserId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/rallies/{rallyId}/transfer-ownership")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    public ResponseEntity<RallyResponse> transferOwnership(
            @PathVariable UUID rallyId,
            @Valid @RequestBody TransferOwnershipRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(rallyService.transferOwnership(rallyId, currentUserId, request.newOwnerUserId()));
    }

    @GetMapping("/users/me/rallies")
    public ResponseEntity<List<RallySummaryResponse>> getMyRallies() {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(rallyQueryService.getMyRallies(currentUserId));
    }
}
