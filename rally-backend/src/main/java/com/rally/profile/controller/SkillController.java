package com.rally.profile.controller;

import com.rally.profile.dto.CreateSkillRequest;
import com.rally.profile.dto.SkillResponse;
import com.rally.profile.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/skills")
@Tag(name = "Skills", description = "Browse and extend the Rally skills catalog")
public class SkillController {

    private final ProfileService profileService;

    public SkillController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "List or search catalog skills")
    public ResponseEntity<List<SkillResponse>> listSkills(@RequestParam(required = false) String search) {
        return ResponseEntity.ok(profileService.listSkills(search));
    }

    @PostMapping
    @Operation(summary = "Create or reuse a normalized custom skill keyword")
    public ResponseEntity<SkillResponse> createSkill(@Valid @RequestBody CreateSkillRequest request) {
        ProfileService.SkillUpsertResult result = profileService.createOrFindSkill(request.name());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.skill());
    }
}
