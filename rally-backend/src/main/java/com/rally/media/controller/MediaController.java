package com.rally.media.controller;

import com.rally.media.dto.UploadSignatureRequest;
import com.rally.media.dto.UploadSignatureResponse;
import com.rally.media.service.MediaService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/media")
@Tag(name = "Media", description = "Signed direct file and image uploads via Cloudinary")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping("/upload-signature")
    @Operation(summary = "Issue a short-lived signed Cloudinary upload payload for avatars, rally media, or workspace files")
    public ResponseEntity<UploadSignatureResponse> createUploadSignature(
            @Valid @RequestBody UploadSignatureRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(mediaService.createSignedUpload(
                currentUserId,
                request.purpose(),
                request.rallyId()
        ));
    }
}
