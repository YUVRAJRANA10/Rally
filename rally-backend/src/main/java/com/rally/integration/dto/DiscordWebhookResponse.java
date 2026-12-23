package com.rally.integration.dto;

import java.time.Instant;

public record DiscordWebhookResponse(
        boolean configured,
        String maskedUrl,
        boolean enabled,
        boolean notifyApplications,
        boolean notifyMembers,
        boolean notifyTasks,
        boolean notifyMeetings,
        Instant updatedAt
) {
    public static DiscordWebhookResponse unconfigured() {
        return new DiscordWebhookResponse(false, null, false, true, true, true, true, null);
    }
}
