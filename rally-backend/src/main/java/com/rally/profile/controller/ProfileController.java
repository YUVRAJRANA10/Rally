package com.rally.profile.controller;

import com.rally.profile.dto.BuilderSummaryResponse;
import com.rally.profile.dto.ProfileResponse;
import com.rally.profile.dto.UpdateProfileRequest;
import com.rally.profile.service.BuilderSearchService;
import com.rally.profile.service.ProfileService;
import com.rally.shared.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class ProfileController {

    private final ProfileService profileService;
    private final BuilderSearchService builderSearchService;

    public ProfileController(ProfileService profileService, BuilderSearchService builderSearchService) {
        this.profileService = profileService;
        this.builderSearchService = builderSearchService;
    }

    @GetMapping("/search")
    public ResponseEntity<List<BuilderSummaryResponse>> searchBuilders(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "10") int limit) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(builderSearchService.searchBuilders(query, currentUserId, limit));
    }

    @GetMapping("/me/profile")
    public ResponseEntity<ProfileResponse> getMyProfile() {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(profileService.getProfile(currentUserId));
    }

    @PutMapping("/me/profile")
    public ResponseEntity<ProfileResponse> updateMyProfile(@Valid @RequestBody UpdateProfileRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(profileService.updateProfile(currentUserId, request));
    }

    @GetMapping("/{userId}/profile")
    public ResponseEntity<ProfileResponse> getPublicProfile(@PathVariable UUID userId) {
        return ResponseEntity.ok(profileService.getProfile(userId));
    }

    @GetMapping("/by-username/{username}/profile")
    public ResponseEntity<ProfileResponse> getPublicProfileByUsername(@PathVariable String username) {
        return ResponseEntity.ok(profileService.getProfileByUsername(username));
    }
}
