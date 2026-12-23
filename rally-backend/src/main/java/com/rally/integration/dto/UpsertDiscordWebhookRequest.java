package com.rally.integration.dto;

import jakarta.validation.constraints.Size;

public record UpsertDiscordWebhookRequest(
        @Size(max = 500, message = "Webhook URL must not exceed 500 characters")
        String webhookUrl,
        Boolean enabled,
        Boolean notifyApplications,
        Boolean notifyMembers,
        Boolean notifyTasks,
        Boolean notifyMeetings
) {
}
