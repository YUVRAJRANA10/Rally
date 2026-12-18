package com.rally.meeting.service;

import java.time.Instant;
import java.util.List;

public interface LiveKitRoomClient {

    void createRoom(String roomName, int emptyTimeoutSeconds);

    void deleteRoom(String roomName);

    List<LiveKitParticipantInfo> listParticipants(String roomName);

    void removeParticipant(String roomName, String identity);

    record LiveKitParticipantInfo(
            String identity,
            String name,
            String state,
            boolean audioMuted,
            boolean videoEnabled,
            Instant joinedAt
    ) {
    }
}
