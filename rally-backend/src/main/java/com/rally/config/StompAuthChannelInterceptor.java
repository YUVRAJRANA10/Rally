package com.rally.config;

import com.rally.membership.service.RallyAuthorizationService;
import com.rally.shared.security.JwtService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.security.Principal;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern RALLY_TOPIC_PATTERN =
            Pattern.compile("^/topic/rally\\.([0-9a-fA-F-]+)\\.(chat|typing|presence|tasks)$");
    private static final Pattern RALLY_APP_PATTERN =
            Pattern.compile("^/app/rally\\.([0-9a-fA-F-]+)\\.(chat|typing)$");
    private static final Pattern USER_QUEUE_PATTERN =
            Pattern.compile("^/user/(?:([0-9a-fA-F-]+)/)?queue/notifications$");

    private final JwtService jwtService;
    private final RallyAuthorizationService rallyAuthorizationService;

    public StompAuthChannelInterceptor(
            JwtService jwtService,
            RallyAuthorizationService rallyAuthorizationService) {
        this.jwtService = jwtService;
        this.rallyAuthorizationService = rallyAuthorizationService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticateConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            UUID userId = requireAuthenticatedUserId(accessor);
            validateSubscribeDestination(accessor.getDestination(), userId);
        } else if (StompCommand.SEND.equals(command)) {
            UUID userId = requireAuthenticatedUserId(accessor);
            validateSendDestination(accessor.getDestination(), userId);
        }

        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Missing or invalid Authorization header on STOMP CONNECT");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (!jwtService.validateToken(token)) {
            throw new MessagingException("Invalid or expired JWT token on STOMP CONNECT");
        }

        UUID userId = jwtService.extractUserId(token);
        accessor.setUser(new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of()));
    }

    private UUID requireAuthenticatedUserId(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user == null || !StringUtils.hasText(user.getName())) {
            throw new MessagingException("WebSocket session is not authenticated");
        }
        try {
            return UUID.fromString(user.getName());
        } catch (IllegalArgumentException ex) {
            throw new MessagingException("Invalid authenticated WebSocket principal");
        }
    }

    private void validateSubscribeDestination(String destination, UUID userId) {
        if (!StringUtils.hasText(destination)) {
            throw new MessagingException("Subscription destination is required");
        }

        Matcher rallyMatcher = RALLY_TOPIC_PATTERN.matcher(destination);
        if (rallyMatcher.matches()) {
            UUID rallyId = UUID.fromString(rallyMatcher.group(1));
            if (!rallyAuthorizationService.isActiveMember(rallyId, userId)) {
                throw new MessagingException("Not an active member of this rally");
            }
            return;
        }

        Matcher userQueueMatcher = USER_QUEUE_PATTERN.matcher(destination);
        if (userQueueMatcher.matches()) {
            String targetUserId = userQueueMatcher.group(1);
            if (targetUserId != null && !targetUserId.equals(userId.toString())) {
                throw new MessagingException("Cannot subscribe to another user's notification queue");
            }
            return;
        }

        throw new MessagingException("Unsupported subscription destination: " + destination);
    }

    private void validateSendDestination(String destination, UUID userId) {
        if (!StringUtils.hasText(destination)) {
            throw new MessagingException("Message destination is required");
        }
        Matcher rallyAppMatcher = RALLY_APP_PATTERN.matcher(destination);
        if (rallyAppMatcher.matches()) {
            UUID rallyId = UUID.fromString(rallyAppMatcher.group(1));
            if (!rallyAuthorizationService.isActiveMember(rallyId, userId)) {
                throw new MessagingException("Not an active member of this rally");
            }
            return;
        }
        throw new MessagingException("Unsupported send destination: " + destination);
    }
}
