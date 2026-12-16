package com.rally.notification.service;

import com.rally.notification.dto.NotificationResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimePublisher(@Autowired(required = false) SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publishNotification(UUID recipientId, NotificationResponse notification) {
        if (messagingTemplate == null || recipientId == null || notification == null) {
            return;
        }
        messagingTemplate.convertAndSendToUser(
                recipientId.toString(),
                "/queue/notifications",
                notification
        );
    }
}
