package com.rally.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.chat.dto.ChatHistoryResponse;
import com.rally.chat.dto.ChatMessageResponse;
import com.rally.chat.dto.SendMessageRequest;
import com.rally.chat.dto.TypingEventRequest;
import com.rally.chat.dto.TypingIndicatorEvent;
import com.rally.chat.dto.UnreadChatResponse;
import com.rally.chat.repository.MessageRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.dto.NotificationResponse;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.task.repository.TaskRepository;
import com.rally.workspace.repository.ActivityRepository;
import com.rally.workspace.repository.ResourceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatWebSocketIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private RallyRepository rallyRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SkillRepository skillRepository;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        messageRepository.deleteAll();
        activityRepository.deleteAll();
        resourceRepository.deleteAll();
        taskRepository.deleteAll();
        notificationRepository.deleteAll();
        invitationRepository.deleteAll();
        applicationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
        skillRepository.deleteAll();
    }

    @Test
    @DisplayName("Should enforce WebSocket STOMP auth and live membership, deliver chat/typing/notifications, and support REST history & unread")
    void realtimeChatNotificationsAndRestHistory() throws Exception {
        AuthPair owner = registerUser("ws-owner@example.com", "Owner");
        AuthPair member = registerUser("ws-member@example.com", "Member");
        AuthPair outsider = registerUser("ws-outsider@example.com", "Outsider");

        UUID rallyId = createRally(owner.token(), "Realtime Rally", 4);
        String inviteId = sendInvite(owner.token(), rallyId, member.userId());
        acceptInvite(member.token(), inviteId);

        // 1. Unauthenticated STOMP CONNECT is rejected
        WebSocketStompClient client = createStompClient();
        String wsUrl = "ws://localhost:" + port + "/ws/websocket";
        assertThatThrownBy(() -> client.connectAsync(
                        wsUrl, new WebSocketHttpHeaders(), new StompHeaders(), new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS))
                .isInstanceOf(Exception.class);

        // 2. Connect owner, member, and outsider with valid JWTs
        BlockingQueue<Throwable> outsiderErrors = new LinkedBlockingQueue<>();
        StompSession ownerSession = connectStomp(client, wsUrl, owner.token(), null);
        StompSession memberSession = connectStomp(client, wsUrl, member.token(), null);
        StompSession outsiderSession = connectStomp(client, wsUrl, outsider.token(), outsiderErrors);

        try {
            BlockingQueue<ChatMessageResponse> ownerChatQueue = new LinkedBlockingQueue<>();
            BlockingQueue<ChatMessageResponse> memberChatQueue = new LinkedBlockingQueue<>();
            BlockingQueue<ChatMessageResponse> outsiderChatQueue = new LinkedBlockingQueue<>();
            BlockingQueue<TypingIndicatorEvent> memberTypingQueue = new LinkedBlockingQueue<>();
            BlockingQueue<NotificationResponse> ownerNotificationQueue = new LinkedBlockingQueue<>();

            subscribe(ownerSession, "/topic/rally." + rallyId + ".chat", ChatMessageResponse.class, ownerChatQueue);
            subscribe(memberSession, "/topic/rally." + rallyId + ".chat", ChatMessageResponse.class, memberChatQueue);
            subscribe(memberSession, "/topic/rally." + rallyId + ".typing", TypingIndicatorEvent.class, memberTypingQueue);
            subscribe(ownerSession, "/user/queue/notifications", NotificationResponse.class, ownerNotificationQueue);

            // Non-member attempting to subscribe to rally topic is rejected (never receives broadcasts)
            outsiderSession.subscribe(
                    "/topic/rally." + rallyId + ".chat",
                    new QueueFrameHandler<>(ChatMessageResponse.class, outsiderChatQueue)
            );

            Thread.sleep(250);

            // 3. Member sends STOMP chat message -> persisted and delivered to both members, never to outsider
            ownerSession.send("/app/rally." + rallyId + ".chat", new SendMessageRequest("Hello team!"));

            ChatMessageResponse deliveredToOwner = ownerChatQueue.poll(5, TimeUnit.SECONDS);
            ChatMessageResponse deliveredToMember = memberChatQueue.poll(5, TimeUnit.SECONDS);
            assertThat(deliveredToOwner).isNotNull();
            assertThat(deliveredToMember).isNotNull();
            assertThat(deliveredToOwner.content()).isEqualTo("Hello team!");
            assertThat(deliveredToOwner.senderDisplayName()).isEqualTo("Owner");
            assertThat(outsiderChatQueue.poll(300, TimeUnit.MILLISECONDS)).isNull();
            assertThat(messageRepository.count()).isEqualTo(1);

            // 4. Typing indicator is delivered ephemerally and NOT persisted
            ownerSession.send("/app/rally." + rallyId + ".typing", new TypingEventRequest(true));
            TypingIndicatorEvent typing = memberTypingQueue.poll(5, TimeUnit.SECONDS);
            assertThat(typing).isNotNull();
            assertThat(typing.userId()).isEqualTo(owner.userId());
            assertThat(typing.typing()).isTrue();
            assertThat(messageRepository.count()).isEqualTo(1);

            // 5. Real-time notification pushed to /user/queue/notifications on application submit
            Instant midpoint = Instant.now();
            Thread.sleep(20);
            postJson(
                    "/api/v1/rallies/" + rallyId + "/applications",
                    outsider.token(),
                    new SubmitApplicationRequest(null, "Can I join?"),
                    String.class
            );
            NotificationResponse pushedNotification = ownerNotificationQueue.poll(5, TimeUnit.SECONDS);
            assertThat(pushedNotification).isNotNull();
            assertThat(pushedNotification.title()).contains("Realtime Rally");

            // 6. Second chat message + REST catch-up (?since=), unread count, mark-read, and non-member 403
            memberSession.send("/app/rally." + rallyId + ".chat", new SendMessageRequest("Second message"));
            assertThat(ownerChatQueue.poll(5, TimeUnit.SECONDS)).isNotNull();

            ResponseEntity<ChatHistoryResponse> sinceRes = getJson(
                    "/api/v1/rallies/" + rallyId + "/messages?since=" + midpoint,
                    owner.token(),
                    ChatHistoryResponse.class
            );
            assertThat(sinceRes.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(sinceRes.getBody().messages()).hasSize(1);
            assertThat(sinceRes.getBody().messages().get(0).content()).isEqualTo("Second message");

            ResponseEntity<UnreadChatResponse> unreadBefore = getJson(
                    "/api/v1/rallies/" + rallyId + "/messages/unread-count",
                    member.token(),
                    UnreadChatResponse.class
            );
            assertThat(unreadBefore.getBody().unreadCount()).isEqualTo(2);

            postJson("/api/v1/rallies/" + rallyId + "/messages/read", member.token(), null, UnreadChatResponse.class);
            ResponseEntity<UnreadChatResponse> unreadAfter = getJson(
                    "/api/v1/rallies/" + rallyId + "/messages/unread-count",
                    member.token(),
                    UnreadChatResponse.class
            );
            assertThat(unreadAfter.getBody().unreadCount()).isZero();

            // Non-member REST access -> 403
            ResponseEntity<String> outsiderRest = getJson(
                    "/api/v1/rallies/" + rallyId + "/messages",
                    outsider.token(),
                    String.class
            );
            assertThat(outsiderRest.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        } finally {
            if (ownerSession.isConnected()) {
                ownerSession.disconnect();
            }
            if (memberSession.isConnected()) {
                memberSession.disconnect();
            }
            if (outsiderSession.isConnected()) {
                outsiderSession.disconnect();
            }
            client.stop();
        }
    }

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        client.setMessageConverter(converter);
        return client;
    }

    private StompSession connectStomp(
            WebSocketStompClient client,
            String wsUrl,
            String token,
            BlockingQueue<Throwable> errorQueue) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);
        return client.connectAsync(wsUrl, new WebSocketHttpHeaders(), connectHeaders, new StompSessionHandlerAdapter() {
            @Override
            public void handleTransportError(StompSession session, Throwable exception) {
                if (errorQueue != null) {
                    errorQueue.offer(exception);
                }
            }
        }).get(5, TimeUnit.SECONDS);
    }

    private <T> void subscribe(
            StompSession session,
            String destination,
            Class<T> type,
            BlockingQueue<T> queue) {
        session.subscribe(destination, new QueueFrameHandler<>(type, queue));
    }

    private AuthPair registerUser(String email, String displayName) throws Exception {
        ResponseEntity<String> res = postJson(
                "/api/v1/auth/register", null, new RegisterRequest(email, "SecurePass123!", displayName), String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode json = objectMapper.readTree(res.getBody());
        return new AuthPair(
                UUID.fromString(json.get("user").get("id").asText()),
                json.get("accessToken").asText()
        );
    }

    private UUID createRally(String token, String title, int maxMembers) throws Exception {
        CreateRallyRequest req = new CreateRallyRequest(
                title, "Realtime test rally description", RallyCategory.STARTUP, maxMembers, null, null, true, List.of());
        ResponseEntity<String> res = postJson("/api/v1/rallies", token, req, String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(objectMapper.readTree(res.getBody()).get("id").asText());
    }

    private String sendInvite(String ownerToken, UUID rallyId, UUID inviteeId) throws Exception {
        ResponseEntity<String> res = postJson(
                "/api/v1/rallies/" + rallyId + "/invitations",
                ownerToken,
                new SendInvitationRequest(inviteeId, null, "Join chat", null),
                String.class
        );
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return objectMapper.readTree(res.getBody()).get("id").asText();
    }

    private void acceptInvite(String inviteeToken, String inviteId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(inviteeToken);
        ResponseEntity<String> res = restTemplate.exchange(
                "http://localhost:" + port + "/api/v1/invitations/" + inviteId + "/accept",
                HttpMethod.PATCH,
                new HttpEntity<>(headers),
                String.class
        );
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private <T> ResponseEntity<T> postJson(String path, String token, Object body, Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(
                "http://localhost:" + port + path,
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                responseType
        );
    }

    private <T> ResponseEntity<T> getJson(String path, String token, Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(
                "http://localhost:" + port + path,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                responseType
        );
    }

    private record AuthPair(UUID userId, String token) {
    }

    private static class QueueFrameHandler<T> implements StompFrameHandler {
        private final Class<T> payloadType;
        private final BlockingQueue<T> queue;

        private QueueFrameHandler(Class<T> payloadType, BlockingQueue<T> queue) {
            this.payloadType = payloadType;
            this.queue = queue;
        }

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return payloadType;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void handleFrame(StompHeaders headers, Object payload) {
            if (payload != null) {
                queue.offer((T) payload);
            }
        }
    }
}
