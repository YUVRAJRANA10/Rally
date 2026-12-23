package com.rally.rally.dto;

import com.rally.rally.domain.RallyCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record CreateRallyRequest(
        @NotBlank(message = "Title is required")
        @Size(min = 3, max = 120, message = "Title must be between 3 and 120 characters")
        String title,

        @NotBlank(message = "Description is required")
        @Size(min = 10, max = 5000, message = "Description must be between 10 and 5000 characters")
        String description,

        @NotNull(message = "Category is required")
        RallyCategory category,

        @NotNull(message = "Max members is required")
        @Min(value = 2, message = "Max members must be at least 2")
        @Max(value = 50, message = "Max members cannot exceed 50")
        Integer maxMembers,

        Instant recruitmentDeadline,

        Instant projectDeadline,

        Boolean isPublic,

        @Valid
        @Size(max = 15, message = "Cannot define more than 15 open roles")
        List<OpenRoleRequest> openRoles,

        @Size(max = 2048, message = "Logo URL must not exceed 2048 characters")
        String logoUrl,

        @Size(max = 255, message = "GitHub repository URL must not exceed 255 characters")
        String githubRepoUrl,

        @Valid
        @Size(max = 5, message = "Cannot attach more than 5 showcase images")
        List<RallyMediaRequest> mediaItems,

        @Valid
        @Size(max = 10, message = "Cannot seed more than 10 starter tasks")
        List<StarterTaskRequest> starterTasks
) {
    public CreateRallyRequest(
            String title,
            String description,
            RallyCategory category,
            Integer maxMembers,
            Instant recruitmentDeadline,
            Instant projectDeadline,
            Boolean isPublic,
            List<OpenRoleRequest> openRoles) {
        this(title, description, category, maxMembers, recruitmentDeadline, projectDeadline,
                isPublic, openRoles, null, null, null, null);
    }

    public CreateRallyRequest(
            String title,
            String description,
            RallyCategory category,
            Integer maxMembers,
            Instant recruitmentDeadline,
            Instant projectDeadline,
            Boolean isPublic,
            List<OpenRoleRequest> openRoles,
            String logoUrl,
            String githubRepoUrl,
            List<RallyMediaRequest> mediaItems) {
        this(title, description, category, maxMembers, recruitmentDeadline, projectDeadline,
                isPublic, openRoles, logoUrl, githubRepoUrl, mediaItems, null);
    }
}
