package com.rally.meeting.service;

import com.rally.meeting.dto.MeetingStatusEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MeetingRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public MeetingRealtimePublisher(@Autowired(required = false) SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publishMeetingStatus(UUID rallyId, MeetingStatusEvent event) {
        if (messagingTemplate == null || rallyId == null || event == null) {
            return;
        }
        messagingTemplate.convertAndSend("/topic/rally." + rallyId + ".meetings", event);
    }
}
