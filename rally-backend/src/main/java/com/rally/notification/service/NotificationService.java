package com.rally.notification.service;

import com.rally.notification.domain.Notification;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.dto.NotificationResponse;
import com.rally.notification.repository.NotificationRepository;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.pagination.PagedResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final RealtimePublisher realtimePublisher;

    public NotificationService(
            NotificationRepository notificationRepository,
            RealtimePublisher realtimePublisher) {
        this.notificationRepository = notificationRepository;
        this.realtimePublisher = realtimePublisher;
    }

    @Transactional
    public NotificationResponse createNotification(
            UUID recipientId,
            UUID rallyId,
            NotificationType type,
            String title,
            String body,
            Map<String, Object> metadata) {
        Notification saved = notificationRepository.save(
                new Notification(recipientId, rallyId, type, title, body, metadata));
        NotificationResponse response = toResponse(saved);
        publishAfterCommit(recipientId, response);
        return response;
    }

    private void publishAfterCommit(UUID recipientId, NotificationResponse response) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    realtimePublisher.publishNotification(recipientId, response);
                }
            });
        } else {
            realtimePublisher.publishNotification(recipientId, response);
        }
    }

    @Transactional(readOnly = true)
    public PagedResponse<NotificationResponse> getNotifications(
            UUID recipientId,
            boolean unreadOnly,
            int page,
            int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<Notification> notificationPage = unreadOnly
                ? notificationRepository.findAllByRecipientIdAndReadFalseOrderByCreatedAtDesc(recipientId, pageable)
                : notificationRepository.findAllByRecipientIdOrderByReadAscCreatedAtDesc(recipientId, pageable);

        List<NotificationResponse> content = notificationPage.getContent().stream()
                .map(this::toResponse)
                .toList();

        return new PagedResponse<>(
                content,
                notificationPage.getNumber(),
                notificationPage.getSize(),
                notificationPage.getTotalElements(),
                notificationPage.getTotalPages(),
                notificationPage.isLast()
        );
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(UUID recipientId) {
        return notificationRepository.countByRecipientIdAndReadFalse(recipientId);
    }

    @Transactional
    public NotificationResponse markRead(UUID notificationId, UUID recipientId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Notification not found: " + notificationId));

        if (!notification.getRecipientId().equals(recipientId)) {
            throw new ForbiddenException("You do not have access to this notification");
        }

        notification.markRead(Instant.now());
        return toResponse(notificationRepository.saveAndFlush(notification));
    }

    @Transactional
    public int markAllRead(UUID recipientId) {
        return notificationRepository.markAllAsRead(recipientId, Instant.now());
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getRallyId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.isRead(),
                notification.getCreatedAt(),
                notification.getReadAt(),
                notification.getMetadata()
        );
    }
}
