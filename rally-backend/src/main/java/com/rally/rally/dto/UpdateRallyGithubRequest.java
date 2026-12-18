package com.rally.rally.dto;

import jakarta.validation.constraints.Size;

public record UpdateRallyGithubRequest(
        @Size(max = 255, message = "GitHub repository link must not exceed 255 characters")
        String githubRepoUrl
) {
}
