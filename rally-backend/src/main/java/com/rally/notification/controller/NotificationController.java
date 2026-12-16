package com.rally.notification.controller;

import com.rally.notification.dto.NotificationResponse;
import com.rally.notification.service.NotificationService;
import com.rally.shared.pagination.PagedResponse;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "User notification retrieval and read-state endpoints")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "List notifications for the current user (unread first)")
    public ResponseEntity<PagedResponse<NotificationResponse>> getNotifications(
            @RequestParam(defaultValue = "false") boolean unread,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(notificationService.getNotifications(currentUserId, unread, page, size));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread notification count for the current user")
    public ResponseEntity<Map<String, Long>> getUnreadCount() {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(Map.of("unreadCount", notificationService.getUnreadCount(currentUserId)));
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "Mark a notification as read")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable UUID notificationId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(notificationService.markRead(notificationId, currentUserId));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all unread notifications as read")
    public ResponseEntity<Map<String, Integer>> markAllRead() {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(Map.of("markedRead", notificationService.markAllRead(currentUserId)));
    }
}
