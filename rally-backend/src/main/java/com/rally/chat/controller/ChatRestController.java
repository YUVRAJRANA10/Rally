package com.rally.chat.controller;

import com.rally.chat.dto.ChatHistoryResponse;
import com.rally.chat.dto.ChatMessageResponse;
import com.rally.chat.dto.SendMessageRequest;
import com.rally.chat.dto.UnreadChatResponse;
import com.rally.chat.service.MessageService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rallies/{rallyId}/messages")
@PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
@Tag(name = "Chat", description = "Member-only rally chat history, unread tracking, and messaging")
public class ChatRestController {

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatRestController(MessageService messageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
    }

    @GetMapping
    @Operation(summary = "Fetch rally chat history (cursor-paginated or since timestamp)")
    public ResponseEntity<ChatHistoryResponse> getHistory(
            @PathVariable UUID rallyId,
            @RequestParam(required = false) Instant before,
            @RequestParam(required = false) Instant since,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(messageService.getHistory(rallyId, before, since, limit));
    }

    @PostMapping
    @Operation(summary = "Send a chat message (persists and broadcasts to subscribers)")
    public ResponseEntity<ChatMessageResponse> sendMessage(
            @PathVariable UUID rallyId,
            @Valid @RequestBody SendMessageRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        ChatMessageResponse saved = messageService.sendMessage(rallyId, currentUserId, request.content());
        messagingTemplate.convertAndSend("/topic/rally." + rallyId + ".chat", saved);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread chat message count for the current member")
    public ResponseEntity<UnreadChatResponse> getUnreadCount(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(messageService.getUnreadCount(rallyId, currentUserId));
    }

    @PostMapping("/read")
    @Operation(summary = "Mark rally chat messages as read up to now")
    public ResponseEntity<UnreadChatResponse> markAsRead(@PathVariable UUID rallyId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(messageService.markAsRead(rallyId, currentUserId));
    }

    @DeleteMapping("/{messageId}")
    @Operation(summary = "Soft-delete a chat message (sender or rally owner)")
    public ResponseEntity<Void> deleteMessage(
            @PathVariable UUID rallyId,
            @PathVariable UUID messageId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        messageService.deleteMessage(rallyId, messageId, currentUserId);
        return ResponseEntity.noContent().build();
    }
}
