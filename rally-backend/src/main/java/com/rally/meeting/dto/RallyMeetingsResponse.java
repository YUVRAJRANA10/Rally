package com.rally.meeting.dto;

import java.util.List;

public record RallyMeetingsResponse(
        boolean livekitConfigured,
        MeetingResponse activeMeeting,
        List<MeetingParticipantResponse> liveParticipants,
        List<MeetingResponse> history
) {
}
