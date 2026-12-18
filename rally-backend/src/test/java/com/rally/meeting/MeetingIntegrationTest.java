package com.rally.meeting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.chat.repository.MessageRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.meeting.repository.MeetingRepository;
import com.rally.meeting.service.LiveKitRoomClient;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.task.repository.TaskRepository;
import com.rally.workspace.repository.ActivityRepository;
import com.rally.workspace.repository.ResourceRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rally.livekit.url=wss://rally-test.livekit.cloud",
        "rally.livekit.api-key=APIRallyTest",
        "rally.livekit.api-secret=rally-test-livekit-secret-key-at-least-32-bytes"
})
class MeetingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LiveKitRoomClient liveKitRoomClient;

    @Autowired
    private MeetingRepository meetingRepository;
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
        meetingRepository.deleteAll();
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
    @DisplayName("Should enforce member access, live meeting lifecycle, participant removal, notifications, and history")
    void endToEndMeetingLifecycle() throws Exception {
        UserSession owner = register("meet-owner@example.com", "Meet Owner");
        UserSession teammate = register("meet-mate@example.com", "Meet Teammate");
        UserSession outsider = register("meet-outsider@example.com", "Meet Outsider");

        String rallyId = createRally(owner.cookie(), "Meet Workspace");
        inviteAndAccept(owner.cookie(), teammate.cookie(), rallyId, teammate.userId());

        // Outsider blocked from meetings list and start
        mockMvc.perform(get("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(outsider.cookie()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(outsider.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());

        // Teammate starts a meeting
        MvcResult startRes = mockMvc.perform(post("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(teammate.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Architecture Sync\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.livekitUrl", is("wss://rally-test.livekit.cloud")))
                .andExpect(jsonPath("$.livekitToken").isNotEmpty())
                .andExpect(jsonPath("$.meeting.title", is("Architecture Sync")))
                .andExpect(jsonPath("$.meeting.isActive", is(true)))
                .andExpect(jsonPath("$.canManage", is(true)))
                .andReturn();

        JsonNode startJson = objectMapper.readTree(startRes.getResponse().getContentAsString());
        String meetingId = startJson.get("meeting").get("id").asText();
        String roomName = startJson.get("meeting").get("livekitRoom").asText();
        verify(liveKitRoomClient).createRoom(eq(roomName), anyInt());

        // Owner receives persistent MEETING_STARTED notification
        mockMvc.perform(get("/api/v1/notifications")
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].type", hasItem("MEETING_STARTED")));

        // Starting a second active meeting conflicts (409)
        mockMvc.perform(post("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Duplicate\"}"))
                .andExpect(status().isConflict());

        // Live participants reported when listing meetings
        when(liveKitRoomClient.listParticipants(roomName)).thenReturn(List.of(
                new LiveKitRoomClient.LiveKitParticipantInfo(
                        teammate.userId().toString(), "Meet Teammate", "ACTIVE", false, true, Instant.now())
        ));

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.livekitConfigured", is(true)))
                .andExpect(jsonPath("$.activeMeeting.id", is(meetingId)))
                .andExpect(jsonPath("$.liveParticipants", hasSize(1)))
                .andExpect(jsonPath("$.liveParticipants[0].name", is("Meet Teammate")));

        // Outsider blocked from joining
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/join", meetingId)
                        .cookie(outsider.cookie())
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Owner joins active meeting
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/join", meetingId)
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.livekitToken").isNotEmpty())
                .andExpect(jsonPath("$.canManage", is(true)));

        // Starter (or owner) removes teammate? Owner removes starter from LiveKit room
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/participants/{userId}/remove", meetingId, teammate.userId())
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isNoContent());
        verify(liveKitRoomClient).removeParticipant(roomName, teammate.userId().toString());

        // Owner ends the meeting
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/end", meetingId)
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", is(false)))
                .andExpect(jsonPath("$.endedAt").isNotEmpty());
        verify(liveKitRoomClient).deleteRoom(roomName);

        // Cannot join an ended meeting
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/join", meetingId)
                        .cookie(teammate.cookie())
                        .with(csrf()))
                .andExpect(status().isConflict());

        // Workspace activity recorded start & end events, and history preserves ended meeting
        mockMvc.perform(get("/api/v1/rallies/{rallyId}/activity", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].eventType", hasItem("MEETING_STARTED")))
                .andExpect(jsonPath("$.content[*].eventType", hasItem("MEETING_ENDED")));

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeMeeting").isEmpty())
                .andExpect(jsonPath("$.history", hasSize(1)));
    }

    @Test
    @DisplayName("Should sync empty presence and auto-close meeting when LiveKit room closes empty")
    void presenceSyncAutoClosesEmptyMeeting() throws Exception {
        UserSession owner = register("sync-owner@example.com", "Sync Owner");
        UserSession outsider = register("sync-outsider@example.com", "Sync Outsider");
        String rallyId = createRally(owner.cookie(), "Auto Close Workspace");

        MvcResult startRes = mockMvc.perform(post("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(owner.cookie())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Quick Huddle\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.meeting.autoCloseAt").isNotEmpty())
                .andReturn();

        JsonNode startJson = objectMapper.readTree(startRes.getResponse().getContentAsString());
        String meetingId = startJson.get("meeting").get("id").asText();
        String roomName = startJson.get("meeting").get("livekitRoom").asText();

        // Outsider blocked from presence-sync
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/presence-sync", meetingId)
                        .cookie(outsider.cookie())
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // While LiveKit shows 1 active participant, presence-sync keeps meeting active and clears autoCloseAt
        when(liveKitRoomClient.inspectRoom(roomName))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(true, 1));
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/presence-sync", meetingId)
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", is(true)))
                .andExpect(jsonPath("$.autoCloseAt").isEmpty());

        // When LiveKit room has expired / 0 participants removed from LiveKit, sync auto-closes cleanly
        when(liveKitRoomClient.inspectRoom(roomName))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(false, 0));
        mockMvc.perform(post("/api/v1/meetings/{meetingId}/presence-sync", meetingId)
                        .cookie(owner.cookie())
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", is(false)))
                .andExpect(jsonPath("$.endedBy").isEmpty())
                .andExpect(jsonPath("$.endedAt").isNotEmpty());

        // Subsequent GET reflects closed meeting and records system MEETING_ENDED activity
        mockMvc.perform(get("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeMeeting").isEmpty())
                .andExpect(jsonPath("$.history", hasSize(1)));

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/activity", rallyId)
                        .cookie(owner.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].eventType", hasItem("MEETING_ENDED")));
    }

    private UserSession register(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(email, "Password123!", displayName))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return new UserSession(UUID.fromString(json.get("user").get("id").asText()), res.getResponse().getCookies());
    }

    private String createRally(Cookie[] ownerCookies, String title) throws Exception {
        CreateRallyRequest req = new CreateRallyRequest(
                title,
                "Building a real-time team workspace and meeting flow.",
                RallyCategory.HACKATHON,
                5,
                null,
                null,
                true,
                List.of()
        );
        MvcResult res = mockMvc.perform(post("/api/v1/rallies")
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }

    private void inviteAndAccept(Cookie[] ownerCookies, Cookie[] targetCookies, String rallyId, UUID targetUserId)
            throws Exception {
        MvcResult invRes = mockMvc.perform(post("/api/v1/rallies/{rallyId}/invitations", rallyId)
                        .cookie(ownerCookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(targetUserId, null, "Welcome!", null))))
                .andExpect(status().isCreated())
                .andReturn();
        String invitationId = objectMapper.readTree(invRes.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(patch("/api/v1/invitations/{id}/accept", invitationId)
                        .cookie(targetCookies)
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    private record UserSession(UUID userId, Cookie[] cookie) {
    }
}
