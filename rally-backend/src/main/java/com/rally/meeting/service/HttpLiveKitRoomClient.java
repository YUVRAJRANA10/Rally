package com.rally.meeting.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.shared.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class HttpLiveKitRoomClient implements LiveKitRoomClient {

    private static final Logger log = LoggerFactory.getLogger(HttpLiveKitRoomClient.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);

    private final LiveKitConfigProperties config;
    private final LiveKitTokenService tokenService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpLiveKitRoomClient(
            LiveKitConfigProperties config,
            LiveKitTokenService tokenService,
            ObjectMapper objectMapper) {
        this.config = config;
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public void createRoom(String roomName, int emptyTimeoutSeconds) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", roomName);
        payload.put("empty_timeout", emptyTimeoutSeconds);
        payload.put("departure_timeout", emptyTimeoutSeconds);
        postTwirp("CreateRoom", roomName, payload, false);
    }

    @Override
    public void deleteRoom(String roomName) {
        postTwirp("DeleteRoom", roomName, Map.of("room", roomName), true);
    }

    @Override
    public LiveKitRoomSnapshot inspectRoom(String roomName) {
        try {
            String body = postTwirp("ListRooms", roomName, Map.of("names", List.of(roomName)), true);
            if (body == null || body.isBlank()) {
                return null;
            }
            JsonNode root = objectMapper.readTree(body);
            JsonNode roomsNode = root.path("rooms");
            if (!roomsNode.isArray()) {
                return new LiveKitRoomSnapshot(false, 0);
            }
            for (JsonNode room : roomsNode) {
                if (roomName.equals(room.path("name").asText())) {
                    int numParticipants = room.path("num_participants").asInt(0);
                    return new LiveKitRoomSnapshot(true, Math.max(0, numParticipants));
                }
            }
            return new LiveKitRoomSnapshot(false, 0);
        } catch (Exception ex) {
            log.debug("Could not inspect LiveKit room {}: {}", roomName, ex.getMessage());
            return null;
        }
    }

    @Override
    public List<LiveKitParticipantInfo> listParticipants(String roomName) {
        String body = postTwirp("ListParticipants", roomName, Map.of("room", roomName), true);
        if (body == null || body.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode participantsNode = root.path("participants");
            if (!participantsNode.isArray()) {
                return List.of();
            }

            List<LiveKitParticipantInfo> result = new ArrayList<>();
            for (JsonNode p : participantsNode) {
                String identity = p.path("identity").asText("");
                if (identity.isBlank()) {
                    continue;
                }
                String name = p.path("name").asText(identity);
                String state = p.path("state").asText("ACTIVE");
                long joinedAtSeconds = parseLong(p.get("joined_at"));
                Instant joinedAt = joinedAtSeconds > 0 ? Instant.ofEpochSecond(joinedAtSeconds) : null;

                boolean hasAudioTrack = false;
                boolean audioMuted = true;
                boolean videoEnabled = false;
                JsonNode tracks = p.path("tracks");
                if (tracks.isArray()) {
                    for (JsonNode track : tracks) {
                        String type = track.path("type").asText("").toUpperCase(Locale.ROOT);
                        boolean muted = track.path("muted").asBoolean(false);
                        if ("AUDIO".equals(type) || "0".equals(type)) {
                            hasAudioTrack = true;
                            if (!muted) {
                                audioMuted = false;
                            }
                        } else if (("VIDEO".equals(type) || "1".equals(type)) && !muted) {
                            videoEnabled = true;
                        }
                    }
                }
                if (!hasAudioTrack) {
                    audioMuted = true;
                }

                result.add(new LiveKitParticipantInfo(
                        identity,
                        name,
                        state,
                        audioMuted,
                        videoEnabled,
                        joinedAt
                ));
            }
            return result;
        } catch (Exception ex) {
            log.warn("Failed to parse LiveKit ListParticipants response for room {}: {}", roomName, ex.getMessage());
            return List.of();
        }
    }

    @Override
    public void removeParticipant(String roomName, String identity) {
        postTwirp("RemoveParticipant", roomName, Map.of("room", roomName, "identity", identity), true);
    }

    private String postTwirp(String method, String roomName, Map<String, Object> payload, boolean ignoreNotFound) {
        try {
            String adminToken = tokenService.createRoomAdminToken(roomName);
            String json = objectMapper.writeValueAsString(payload);
            URI uri = URI.create(config.getServerHttpUrl() + "/twirp/livekit.RoomService/" + method);

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", "Bearer " + adminToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }
            if (ignoreNotFound && status == 404) {
                return null;
            }
            if (ignoreNotFound && response.body() != null
                    && response.body().toLowerCase(Locale.ROOT).contains("not_found")) {
                return null;
            }
            log.warn("LiveKit RoomService.{} returned status {}: {}", method, status, response.body());
            throw new ServiceUnavailableException(
                    "LiveKit meeting service rejected the room request (HTTP " + status + ")",
                    "LIVEKIT_ERROR"
            );
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Interrupted while contacting LiveKit meeting service", "LIVEKIT_UNAVAILABLE");
        } catch (Exception ex) {
            log.warn("Unable to reach LiveKit RoomService.{}: {}", method, ex.getMessage());
            throw new ServiceUnavailableException("Unable to reach LiveKit meeting service right now", "LIVEKIT_UNAVAILABLE");
        }
    }

    private long parseLong(JsonNode node) {
        if (node == null || node.isNull()) {
            return 0L;
        }
        if (node.isNumber()) {
            return node.asLong();
        }
        try {
            return Long.parseLong(node.asText("0"));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }
}
