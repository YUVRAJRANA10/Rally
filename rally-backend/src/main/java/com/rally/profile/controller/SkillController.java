package com.rally.profile.controller;

import com.rally.profile.dto.SkillResponse;
import com.rally.profile.service.ProfileService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/skills")
public class SkillController {

    private final ProfileService profileService;

    public SkillController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ResponseEntity<List<SkillResponse>> listSkills(@RequestParam(required = false) String search) {
        return ResponseEntity.ok(profileService.listSkills(search));
    }
}
