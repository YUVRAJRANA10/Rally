package com.rally.chat.service;

import com.rally.chat.domain.Message;
import com.rally.chat.dto.ChatHistoryResponse;
import com.rally.chat.dto.ChatMessageResponse;
import com.rally.chat.dto.TypingIndicatorEvent;
import com.rally.chat.dto.UnreadChatResponse;
import com.rally.chat.repository.MessageRepository;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MessageService {

    private static final int MAX_LIMIT = 100;
    private static final int MAX_CONTENT_LENGTH = 4000;

    private final MessageRepository messageRepository;
    private final MembershipService membershipService;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final ProfileService profileService;
    private final RallyQueryService rallyQueryService;

    public MessageService(
            MessageRepository messageRepository,
            MembershipService membershipService,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            RallyQueryService rallyQueryService) {
        this.messageRepository = messageRepository;
        this.membershipService = membershipService;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.rallyQueryService = rallyQueryService;
    }

    @Transactional
    public ChatMessageResponse sendMessage(UUID rallyId, UUID senderId, String rawContent) {
        if (!membershipService.isActiveMember(rallyId, senderId)) {
            throw new ForbiddenException("Only active rally members can send chat messages");
        }
        rallyQueryService.assertWorkspaceWritable(rallyId);
        if (!StringUtils.hasText(rawContent)) {
            throw new BadRequestException("Message content is required");
        }
        String trimmed = rawContent.trim();
        if (trimmed.length() > MAX_CONTENT_LENGTH) {
            throw new BadRequestException("Message must be at most " + MAX_CONTENT_LENGTH + " characters");
        }

        Message saved = messageRepository.saveAndFlush(new Message(rallyId, senderId, trimmed));
        var sender = profileService.getIdentitySummary(senderId);
        return toResponse(saved, sender.displayName(), sender.username(), sender.avatarUrl());
    }

    @Transactional(readOnly = true)
    public ChatHistoryResponse getHistory(UUID rallyId, Instant before, Instant since, int limit) {
        if (since != null) {
            List<Message> sinceMessages = messageRepository.findSinceTimestamp(rallyId, since);
            List<ChatMessageResponse> responses = toResponses(sinceMessages);
            Instant nextCursor = responses.isEmpty() ? null : responses.get(responses.size() - 1).createdAt();
            return new ChatHistoryResponse(responses, false, nextCursor);
        }

        int safeLimit = Math.min(Math.max(1, limit), MAX_LIMIT);
        Pageable pageable = PageRequest.of(0, safeLimit);
        Page<Message> page = before != null
                ? messageRepository.findBeforeCursor(rallyId, before, pageable)
                : messageRepository.findAllByRallyIdAndDeletedFalseOrderByCreatedAtDescIdDesc(rallyId, pageable);

        List<ChatMessageResponse> responses = toResponses(page.getContent());
        Instant nextCursor = responses.isEmpty() ? null : responses.get(responses.size() - 1).createdAt();
        return new ChatHistoryResponse(responses, page.hasNext(), nextCursor);
    }

    @Transactional(readOnly = true)
    public UnreadChatResponse getUnreadCount(UUID rallyId, UUID userId) {
        Optional<Instant> lastReadAt = membershipService.getLastReadAt(rallyId, userId);
        long count = lastReadAt
                .map(ts -> messageRepository.countByRallyIdAndDeletedFalseAndCreatedAtAfter(rallyId, ts))
                .orElseGet(() -> messageRepository.countByRallyIdAndDeletedFalse(rallyId));
        return new UnreadChatResponse(count, lastReadAt.orElse(null));
    }

    @Transactional
    public UnreadChatResponse markAsRead(UUID rallyId, UUID userId) {
        Instant readAt = membershipService.markChatRead(rallyId, userId);
        return new UnreadChatResponse(0L, readAt);
    }

    @Transactional
    public void deleteMessage(UUID rallyId, UUID messageId, UUID currentUserId) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        Message message = messageRepository.findByIdAndRallyIdAndDeletedFalse(messageId, rallyId)
                .orElseThrow(() -> new NotFoundException("Message not found: " + messageId));

        boolean isSender = message.getSenderId().equals(currentUserId);
        if (!isSender && !rallyAuthorizationService.isOwner(rallyId, currentUserId)) {
            throw new ForbiddenException("Only the message sender or rally owner can delete this message");
        }

        message.softDelete();
        messageRepository.saveAndFlush(message);
    }

    @Transactional(readOnly = true)
    public TypingIndicatorEvent buildTypingEvent(UUID rallyId, UUID userId, boolean typing) {
        if (!membershipService.isActiveMember(rallyId, userId)) {
            throw new ForbiddenException("Only active rally members can send typing events");
        }
        String displayName = profileService.getDisplayName(userId);
        return new TypingIndicatorEvent(rallyId, userId, displayName, typing);
    }

    private List<ChatMessageResponse> toResponses(List<Message> messages) {
        if (messages.isEmpty()) {
            return List.of();
        }
        Set<UUID> senderIds = messages.stream().map(Message::getSenderId).collect(Collectors.toSet());
        var identities = profileService.getIdentitySummariesByUserIds(senderIds);
        return messages.stream()
                .map(m -> {
                    var sender = identities.get(m.getSenderId());
                    return toResponse(
                            m,
                            sender != null ? sender.displayName() : "Unknown",
                            sender != null ? sender.username() : null,
                            sender != null ? sender.avatarUrl() : null
                    );
                })
                .toList();
    }

    private ChatMessageResponse toResponse(
            Message m,
            String senderDisplayName,
            String senderUsername,
            String senderAvatarUrl) {
        return new ChatMessageResponse(
                m.getId(),
                m.getRallyId(),
                m.getSenderId(),
                senderDisplayName,
                senderUsername,
                senderAvatarUrl,
                m.getContent(),
                m.isDeleted(),
                m.getCreatedAt(),
                m.getEditedAt()
        );
    }
}
