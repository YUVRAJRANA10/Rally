package com.rally.integration.dto;

public record DiscordStatusResponse(
        boolean configured,
        boolean enabled,
        boolean notifyApplications,
        boolean notifyMembers,
        boolean notifyTasks,
        boolean notifyMeetings
) {
    public static DiscordStatusResponse unconfigured() {
        return new DiscordStatusResponse(false, false, true, true, true, true);
    }
}
