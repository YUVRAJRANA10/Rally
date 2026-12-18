package com.rally.meeting;

import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.service.AuthService;
import com.rally.meeting.dto.CreateMeetingRequest;
import com.rally.meeting.dto.JoinMeetingResponse;
import com.rally.meeting.dto.MeetingResponse;
import com.rally.meeting.repository.MeetingRepository;
import com.rally.meeting.service.LiveKitRoomClient;
import com.rally.meeting.service.MeetingService;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.service.RallyService;
import com.rally.shared.exception.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("pgtest")
@TestPropertySource(properties = {
        "rally.livekit.url=wss://pgtest.livekit.cloud",
        "rally.livekit.api-key=APIPgTestKey",
        "rally.livekit.api-secret=rally-pgtest-livekit-secret-key-at-least-32-bytes"
})
@EnabledIfEnvironmentVariable(named = "PG_TEST_DB_PASSWORD", matches = ".+")
class MeetingPostgresConcurrencyIT {

    @MockitoBean
    private LiveKitRoomClient liveKitRoomClient;

    @Autowired
    private AuthService authService;
    @Autowired
    private RallyService rallyService;
    @Autowired
    private MeetingService meetingService;
    @Autowired
    private MeetingRepository meetingRepository;
    @Autowired
    private SkillRepository skillRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<UUID> createdRallyIds = new ArrayList<>();
    private final List<UUID> createdUserIds = new ArrayList<>();

    @BeforeEach
    void verifyIsolatedDatabase() {
        String dbName = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        assertThat(dbName).isEqualTo("rally_test");
        createdRallyIds.clear();
        createdUserIds.clear();
    }

    @AfterEach
    void targetedCleanup() {
        for (UUID rallyId : createdRallyIds) {
            jdbcTemplate.update("DELETE FROM meetings WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM activity_events WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM notifications WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM memberships WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM rallies WHERE id = ?", rallyId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id = ?", userId);
            jdbcTemplate.update("DELETE FROM memberships WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM user_profiles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        assertThat(skillRepository.count()).isGreaterThanOrEqualTo(30);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Concurrent meeting starts allow only one active meeting via lock and V16 partial index")
    void concurrentStartsEnforceSingleActiveMeetingAndAllowRestartAfterEnd() throws Exception {
        AuthResponse ownerAuth = authService.register(new RegisterRequest(
                "pg-meet-owner-" + UUID.randomUUID() + "@example.com",
                "Password123!",
                "PG Meet Owner"
        ));
        UUID ownerId = ownerAuth.user().id();
        createdUserIds.add(ownerId);

        RallyResponse rally = rallyService.createRally(ownerId, new CreateRallyRequest(
                "PG Concurrent Meeting Rally",
                "Verifying PostgreSQL V16 meetings concurrency and partial index.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                true,
                List.of()
        ));
        UUID rallyId = rally.id();
        createdRallyIds.add(rallyId);

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger startedCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    JoinMeetingResponse res = meetingService.startMeeting(
                            rallyId, ownerId, new CreateMeetingRequest("Standup " + idx));
                    if (res.meeting().isActive()) {
                        startedCount.incrementAndGet();
                    }
                } catch (ConflictException ex) {
                    conflictCount.incrementAndGet();
                }
                return null;
            }));
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(startedCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(threads - 1);

        var active = meetingRepository.findFirstByRallyIdAndActiveTrueOrderByStartedAtDesc(rallyId);
        assertThat(active).isPresent();
        UUID firstMeetingId = active.get().getId();

        // Direct SQL duplicate active row blocked by V16 partial unique index uq_one_active_meeting_per_rally
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO meetings (id, rally_id, created_by, livekit_room, title, is_active) VALUES (?, ?, ?, ?, ?, TRUE)",
                UUID.randomUUID(), rallyId, ownerId, "direct-dup-" + UUID.randomUUID(), "Direct Dup"))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Ending allows starting a new active meeting while preserving history
        MeetingResponse ended = meetingService.endMeeting(firstMeetingId, ownerId);
        assertThat(ended.isActive()).isFalse();

        JoinMeetingResponse second = meetingService.startMeeting(
                rallyId, ownerId, new CreateMeetingRequest("Follow-up Call"));
        assertThat(second.meeting().isActive()).isTrue();
        assertThat(second.meeting().emptySince()).isNotNull();
        assertThat(second.meeting().autoCloseAt()).isNotNull();
        assertThat(meetingRepository.findAllByRallyIdOrderByStartedAtDesc(rallyId)).hasSize(2);

        // V17 empty-room reconciliation: missing LiveKit room closes active row cleanly on PostgreSQL
        org.mockito.Mockito.when(liveKitRoomClient.inspectRoom(second.meeting().livekitRoom()))
                .thenReturn(new LiveKitRoomClient.LiveKitRoomSnapshot(false, 0));
        assertThat(meetingService.reconcileMeetingPresence(second.meeting().id())).isTrue();
        assertThat(meetingRepository.findFirstByRallyIdAndActiveTrueOrderByStartedAtDesc(rallyId)).isEmpty();
    }
}
