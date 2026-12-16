package com.rally.chat.controller;

import com.rally.chat.dto.ChatMessageResponse;
import com.rally.chat.dto.SendMessageRequest;
import com.rally.chat.dto.TypingEventRequest;
import com.rally.chat.dto.TypingIndicatorEvent;
import com.rally.chat.service.MessageService;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.UUID;

@Controller
public class ChatWebSocketController {

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatWebSocketController(MessageService messageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/rally.{rallyId}.chat")
    public void handleChatMessage(
            @DestinationVariable UUID rallyId,
            @Payload SendMessageRequest request,
            Principal principal) {
        UUID senderId = extractUserId(principal);
        ChatMessageResponse saved = messageService.sendMessage(
                rallyId, senderId, request != null ? request.content() : null);
        messagingTemplate.convertAndSend("/topic/rally." + rallyId + ".chat", saved);
    }

    @MessageMapping("/rally.{rallyId}.typing")
    public void handleTyping(
            @DestinationVariable UUID rallyId,
            @Payload(required = false) TypingEventRequest request,
            Principal principal) {
        UUID userId = extractUserId(principal);
        boolean isTyping = request == null || request.typing();
        TypingIndicatorEvent event = messageService.buildTypingEvent(rallyId, userId, isTyping);
        messagingTemplate.convertAndSend("/topic/rally." + rallyId + ".typing", event);
    }

    private UUID extractUserId(Principal principal) {
        if (principal == null || principal.getName() == null) {
            throw new MessagingException("Authentication is required");
        }
        return UUID.fromString(principal.getName());
    }
}
