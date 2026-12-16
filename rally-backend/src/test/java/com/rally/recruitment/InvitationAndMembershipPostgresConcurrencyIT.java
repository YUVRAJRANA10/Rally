package com.rally.recruitment;

import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.service.AuthService;
import com.rally.membership.repository.MembershipRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.repository.OpenRoleRepository;
import com.rally.rally.repository.RallyRepository;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.Invitation;
import com.rally.recruitment.domain.InvitationStatus;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.recruitment.service.ApplicationService;
import com.rally.recruitment.service.InvitationService;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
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
@EnabledIfEnvironmentVariable(named = "PG_TEST_DB_PASSWORD", matches = ".+")
class InvitationAndMembershipPostgresConcurrencyIT {

    @Autowired
    private AuthService authService;

    @Autowired
    private RallyService rallyService;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private OpenRoleRepository openRoleRepository;

    @Autowired
    private RallyRepository rallyRepository;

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
            jdbcTemplate.update("DELETE FROM messages WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM activity_events WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM notifications WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM invitations WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM applications WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM memberships WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM rallies WHERE id = ?", rallyId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id = ?", userId);
            jdbcTemplate.update("DELETE FROM invitations WHERE invitee_id = ? OR invited_by = ?", userId, userId);
            jdbcTemplate.update("DELETE FROM applications WHERE applicant_id = ?", userId);
            jdbcTemplate.update("DELETE FROM memberships WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM user_profiles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        assertThat(skillRepository.count()).isGreaterThanOrEqualTo(30);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Concurrent invitation acceptances enforce rally capacity and open-role slots")
    void concurrentInvitationAcceptancesRespectRallyAndRoleCapacity() throws Exception {
        // 1. 5 concurrent invitation acceptances for final rally slot (maxMembers = 2)
        UUID ownerId = registerTestUser("pg-inv-owner");
        RallyResponse rally = createTestRally(ownerId, "PG Invite Cap", 2, true, List.of());

        List<Runnable> acceptTasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UUID inviteeId = registerTestUser("pg-inv-cap-" + i);
            UUID inviteId = invitationService.sendInvitation(
                    rally.id(), ownerId, new SendInvitationRequest(inviteeId, null, "Join", null)).id();
            acceptTasks.add(() -> invitationService.acceptInvitation(inviteId, inviteeId));
        }

        ConcurrencyOutcome capOutcome = runConcurrently(acceptTasks);
        assertThat(capOutcome.successCount()).isEqualTo(1);
        assertThat(capOutcome.conflictCount()).isEqualTo(4);
        assertThat(capOutcome.unexpectedErrors()).isEmpty();

        Rally updatedCap = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(updatedCap.getCurrentMemberCount()).isEqualTo(2);
        assertThat(updatedCap.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id())).hasSize(2);

        // 2. 2 concurrent invitation acceptances for a 1-slot open role
        UUID roleOwnerId = registerTestUser("pg-inv-role-owner");
        RallyResponse roleRally = createTestRally(
                roleOwnerId,
                "PG Invite Role Cap",
                5,
                false,
                List.of(new OpenRoleRequest("Security", "AppSec", 1, Set.of()))
        );
        UUID roleId = roleRally.openRoles().get(0).id();

        UUID inviteeA = registerTestUser("pg-inv-role-a");
        UUID inviteeB = registerTestUser("pg-inv-role-b");
        UUID invA = invitationService.sendInvitation(
                roleRally.id(), roleOwnerId, new SendInvitationRequest(inviteeA, roleId, "A", null)).id();
        UUID invB = invitationService.sendInvitation(
                roleRally.id(), roleOwnerId, new SendInvitationRequest(inviteeB, roleId, "B", null)).id();

        ConcurrencyOutcome roleOutcome = runConcurrently(List.of(
                () -> invitationService.acceptInvitation(invA, inviteeA),
                () -> invitationService.acceptInvitation(invB, inviteeB)
        ));
        assertThat(roleOutcome.successCount()).isEqualTo(1);
        assertThat(roleOutcome.conflictCount()).isEqualTo(1);
        assertThat(roleOutcome.unexpectedErrors()).isEmpty();

        OpenRole updatedRole = openRoleRepository.findByIdAndRallyId(roleId, roleRally.id()).orElseThrow();
        assertThat(updatedRole.getSlotsFilled()).isEqualTo(1);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Application acceptance and invitation acceptance racing for last slot serialize cleanly")
    void applicationAndInvitationAcceptancesRacingSerializeCleanly() throws Exception {
        UUID ownerId = registerTestUser("pg-cross-owner");
        UUID applicantId = registerTestUser("pg-cross-app");
        UUID inviteeId = registerTestUser("pg-cross-inv");
        RallyResponse rally = createTestRally(ownerId, "PG Cross Race", 2, true, List.of());

        UUID appId = applicationService.submitApplication(
                rally.id(), applicantId, new SubmitApplicationRequest(null, "Apply")).id();
        UUID inviteId = invitationService.sendInvitation(
                rally.id(), ownerId, new SendInvitationRequest(inviteeId, null, "Invite", null)).id();

        ConcurrencyOutcome outcome = runConcurrently(List.of(
                () -> applicationService.acceptApplication(rally.id(), appId, ownerId),
                () -> invitationService.acceptInvitation(inviteId, inviteeId)
        ));

        assertThat(outcome.successCount()).isEqualTo(1);
        assertThat(outcome.conflictCount()).isEqualTo(1);
        assertThat(outcome.unexpectedErrors()).isEmpty();

        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id())).hasSize(2);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: V8 partial unique index, member departure slot release, D5 manual reopen, and D4 rejoin")
    void invitationPartialIndexAndDepartureLeaveRemoveD5Behavior() throws Exception {
        UUID ownerId = registerTestUser("pg-dep-owner");
        UUID memberId = registerTestUser("pg-dep-member");
        RallyResponse rally = createTestRally(
                ownerId,
                "PG Departure D5",
                2,
                false,
                List.of(new OpenRoleRequest("Data Eng", "Pipelines", 1, Set.of()))
        );
        UUID roleId = rally.openRoles().get(0).id();

        UUID inviteId = invitationService.sendInvitation(
                rally.id(), ownerId, new SendInvitationRequest(memberId, roleId, "Join", null)).id();

        // Direct SQL duplicate PENDING insert triggers V8 partial unique index uq_one_pending_invitation_per_user
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO invitations (rally_id, invitee_id, invited_by, status) VALUES (?, ?, ?, 'PENDING')",
                rally.id(), memberId, ownerId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_one_pending_invitation_per_user");

        // Accept fills capacity -> CLOSED, slotsFilled = 1
        invitationService.acceptInvitation(inviteId, memberId);
        Rally fullRally = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(fullRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(fullRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);

        // Concurrent leave + owner remove of the same member -> only 1 succeeds, count becomes 1, no underflow!
        ConcurrencyOutcome departOutcome = runConcurrently(List.of(
                () -> rallyService.leaveRally(rally.id(), memberId),
                () -> rallyService.removeMember(rally.id(), memberId)
        ));
        assertThat(departOutcome.unexpectedErrors()).isEmpty();
        assertThat(departOutcome.successCount()).isEqualTo(1);

        Rally afterDepart = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(afterDepart.getCurrentMemberCount()).isEqualTo(1);
        // D5: does NOT auto-reopen
        assertThat(afterDepart.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(openRoleRepository.findByIdAndRallyId(roleId, rally.id()).orElseThrow().getSlotsFilled()).isZero();

        // Owner manually reopens and re-invites former member -> preserves departed row + creates new active row (D4)
        rallyService.updateRecruitmentStatus(
                rally.id(), ownerId, new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN));
        UUID rejoinInviteId = invitationService.sendInvitation(
                rally.id(), ownerId, new SendInvitationRequest(memberId, roleId, "Rejoin", null)).id();
        invitationService.acceptInvitation(rejoinInviteId, memberId);

        Integer totalMemberRowsForUser = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM memberships WHERE rally_id = ? AND user_id = ?",
                Integer.class, rally.id(), memberId);
        assertThat(totalMemberRowsForUser).isEqualTo(2);
        assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id())).hasSize(2);
        List<Invitation> history = invitationRepository.findAllByInviteeIdOrderByCreatedAtDesc(memberId);
        assertThat(history).hasSize(2).extracting(Invitation::getStatus).containsOnly(InvitationStatus.ACCEPTED);
    }

    private ConcurrencyOutcome runConcurrently(List<Runnable> tasks) throws Exception {
        int threads = tasks.size();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();
        List<Throwable> unexpectedErrors = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Runnable task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        task.run();
                        successCount.incrementAndGet();
                    } catch (ConflictException | ForbiddenException | NotFoundException ex) {
                        conflictCount.incrementAndGet();
                    } catch (Throwable t) {
                        unexpectedErrors.add(t);
                    }
                }));
            }

            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            for (Future<?> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        return new ConcurrencyOutcome(successCount.get(), conflictCount.get(), unexpectedErrors);
    }

    private UUID registerTestUser(String prefix) {
        String email = prefix + "-" + UUID.randomUUID() + "@example.com";
        AuthResponse response = authService.register(new RegisterRequest(email, "SecurePass123!", prefix));
        UUID userId = response.user().id();
        createdUserIds.add(userId);
        return userId;
    }

    private RallyResponse createTestRally(
            UUID ownerId,
            String title,
            int maxMembers,
            boolean isPublic,
            List<OpenRoleRequest> roles) {
        RallyResponse rally = rallyService.createRally(ownerId, new CreateRallyRequest(
                title,
                "Slice 3B PostgreSQL concurrency verification.",
                RallyCategory.STARTUP,
                maxMembers,
                null,
                null,
                isPublic,
                roles
        ));
        createdRallyIds.add(rally.id());
        return rally;
    }

    private record ConcurrencyOutcome(int successCount, int conflictCount, List<Throwable> unexpectedErrors) {
    }
}
