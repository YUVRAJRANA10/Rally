package com.rally.recruitment;

import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.service.AuthService;
import com.rally.membership.repository.MembershipRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.UpdateRallyRequest;
import com.rally.rally.dto.UpdateRallyStatusRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.repository.OpenRoleRepository;
import com.rally.rally.repository.RallyRepository;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.domain.Application;
import com.rally.recruitment.domain.ApplicationStatus;
import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.recruitment.service.ApplicationService;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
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

import java.sql.Timestamp;
import java.time.Instant;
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
class ApplicationPostgresConcurrencyIT {

    @Autowired
    private AuthService authService;

    @Autowired
    private RallyService rallyService;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private ApplicationRepository applicationRepository;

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
    void verifyIsolatedTestDatabase() {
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
            jdbcTemplate.update("DELETE FROM applications WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM memberships WHERE rally_id = ?", rallyId);
            jdbcTemplate.update("DELETE FROM rallies WHERE id = ?", rallyId);
        }
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE recipient_id = ?", userId);
            jdbcTemplate.update("DELETE FROM applications WHERE applicant_id = ?", userId);
            jdbcTemplate.update("DELETE FROM memberships WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM user_profiles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        assertThat(skillRepository.count()).isGreaterThanOrEqualTo(30);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Concurrent acceptances enforce rally maxMembers via SELECT FOR UPDATE")
    void concurrentAcceptancesRespectRallyCapacityOnPostgres() throws Exception {
        UUID ownerId = registerTestUser("pg-owner-cap");
        RallyResponse rally = createTestRally(ownerId, "PG Cap Rally", 2, List.of());

        List<UUID> applicationIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UUID applicantId = registerTestUser("pg-cap-app-" + i);
            ApplicationResponse app = applicationService.submitApplication(
                    rally.id(), applicantId, new SubmitApplicationRequest(null, "Ready to join"));
            applicationIds.add(app.id());
        }

        ConcurrencyOutcome outcome = runConcurrently(applicationIds.stream()
                .map(appId -> (Runnable) () -> applicationService.acceptApplication(rally.id(), appId, ownerId))
                .toList());

        assertThat(outcome.successCount()).isEqualTo(1);
        assertThat(outcome.conflictCount()).isEqualTo(4);
        assertThat(outcome.unexpectedErrors()).isEmpty();

        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id())).hasSize(2);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Concurrent acceptances enforce open_roles.slots_total via SELECT FOR UPDATE")
    void concurrentAcceptancesRespectOpenRoleCapacityOnPostgres() throws Exception {
        UUID ownerId = registerTestUser("pg-owner-role");
        RallyResponse rally = createTestRally(
                ownerId,
                "PG Role Rally",
                5,
                List.of(new OpenRoleRequest("Platform Engineer", "Infra", 1, Set.of()))
        );
        UUID roleId = rally.openRoles().get(0).id();

        UUID applicantA = registerTestUser("pg-role-a");
        UUID applicantB = registerTestUser("pg-role-b");
        UUID appA = applicationService.submitApplication(
                rally.id(), applicantA, new SubmitApplicationRequest(roleId, "App A")).id();
        UUID appB = applicationService.submitApplication(
                rally.id(), applicantB, new SubmitApplicationRequest(roleId, "App B")).id();

        ConcurrencyOutcome outcome = runConcurrently(List.of(
                () -> applicationService.acceptApplication(rally.id(), appA, ownerId),
                () -> applicationService.acceptApplication(rally.id(), appB, ownerId)
        ));

        assertThat(outcome.successCount()).isEqualTo(1);
        assertThat(outcome.conflictCount()).isEqualTo(1);
        assertThat(outcome.unexpectedErrors()).isEmpty();

        OpenRole updatedRole = openRoleRepository.findByIdAndRallyId(roleId, rally.id()).orElseThrow();
        assertThat(updatedRole.getSlotsFilled()).isEqualTo(1);

        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.OPEN);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Partial unique indexes enforce one pending application and one active membership while preserving history")
    void partialUniqueIndexesEnforceSinglePendingAndSingleActiveMembership() throws Exception {
        UUID ownerId = registerTestUser("pg-owner-idx");
        UUID applicantId = registerTestUser("pg-app-idx");
        RallyResponse rally = createTestRally(ownerId, "PG Partial Index Rally", 5, List.of());

        // 1. Concurrent submitApplication from the same user -> 1 succeeds, 3 ConflictException
        List<Runnable> submitTasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            submitTasks.add(() -> applicationService.submitApplication(
                    rally.id(), applicantId, new SubmitApplicationRequest(null, "Concurrent apply")));
        }
        ConcurrencyOutcome submitOutcome = runConcurrently(submitTasks);
        assertThat(submitOutcome.successCount()).isEqualTo(1);
        assertThat(submitOutcome.conflictCount()).isEqualTo(3);
        assertThat(submitOutcome.unexpectedErrors()).isEmpty();

        // 2. Direct SQL insert verifies PostgreSQL partial unique index uq_one_pending_application_per_user
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO applications (rally_id, applicant_id, status) VALUES (?, ?, 'PENDING')",
                rally.id(), applicantId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_one_pending_application_per_user");

        // 3. Reject -> Reapply -> Withdraw -> Reapply preserves full application history
        UUID firstAppId = applicationRepository.findAllByRallyIdAndStatusOrderByCreatedAtDesc(
                rally.id(), ApplicationStatus.PENDING).get(0).getId();
        applicationService.rejectApplication(rally.id(), firstAppId, ownerId);

        UUID secondAppId = applicationService.submitApplication(
                rally.id(), applicantId, new SubmitApplicationRequest(null, "Reapply after reject")).id();
        applicationService.withdrawApplication(rally.id(), secondAppId, applicantId);

        UUID thirdAppId = applicationService.submitApplication(
                rally.id(), applicantId, new SubmitApplicationRequest(null, "Reapply after withdraw")).id();

        assertThat(applicationRepository.findAllByApplicantIdOrderByCreatedAtDesc(applicantId))
                .extracting(com.rally.recruitment.domain.Application::getStatus)
                .containsExactlyInAnyOrder(
                        ApplicationStatus.REJECTED,
                        ApplicationStatus.WITHDRAWN,
                        ApplicationStatus.PENDING
                );

        // 4. Historical departed membership + active membership allowed, duplicate active blocked by uq_one_active_membership_per_user
        jdbcTemplate.update(
                "INSERT INTO memberships (rally_id, user_id, role, joined_at, left_at, departure_reason) " +
                        "VALUES (?, ?, 'MEMBER', ?, ?, 'LEFT')",
                rally.id(),
                applicantId,
                Timestamp.from(Instant.now().minusSeconds(3600)),
                Timestamp.from(Instant.now().minusSeconds(1800))
        );

        applicationService.acceptApplication(rally.id(), thirdAppId, ownerId);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO memberships (rally_id, user_id, role) VALUES (?, ?, 'MEMBER')",
                rally.id(), applicantId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_one_active_membership_per_user");
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Closing recruitment and reopening serialize cleanly with acceptance and capacity bounds")
    void acceptanceRacingWithRecruitmentCloseAndReopenSerializesOnPostgres() throws Exception {
        // 1. Accept vs close recruitment across several runs: closing first blocks acceptance; accepting first keeps count
        for (int round = 0; round < 5; round++) {
            UUID ownerId = registerTestUser("pg-close-owner-" + round);
            UUID applicantId = registerTestUser("pg-close-app-" + round);
            RallyResponse rally = createTestRally(ownerId, "PG Close Race " + round, 3, List.of());
            UUID appId = applicationService.submitApplication(
                    rally.id(), applicantId, new SubmitApplicationRequest(null, "Joining")).id();

            ConcurrencyOutcome outcome = runConcurrently(List.of(
                    () -> applicationService.acceptApplication(rally.id(), appId, ownerId),
                    () -> rallyService.updateRecruitmentStatus(
                            rally.id(), ownerId, new UpdateRecruitmentStatusRequest(RecruitmentStatus.CLOSED))
            ));

            assertThat(outcome.unexpectedErrors()).isEmpty();
            Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
            Application updatedApp = applicationRepository.findById(appId).orElseThrow();
            int activeMembers = membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id()).size();

            assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
            assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(activeMembers);
            if (updatedApp.getStatus() == ApplicationStatus.ACCEPTED) {
                assertThat(outcome.successCount()).isEqualTo(2);
                assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
            } else {
                assertThat(updatedApp.getStatus()).isEqualTo(ApplicationStatus.PENDING);
                assertThat(outcome.successCount()).isEqualTo(1);
                assertThat(outcome.conflictCount()).isEqualTo(1);
                assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(1);
            }
        }

        // 2. Filling the last slot while owner tries to reopen recruitment must never reopen while full
        UUID ownerId = registerTestUser("pg-reopen-owner");
        UUID applicantId = registerTestUser("pg-reopen-app");
        RallyResponse fullCandidate = createTestRally(ownerId, "PG Reopen Guard", 2, List.of());
        UUID appId = applicationService.submitApplication(
                fullCandidate.id(), applicantId, new SubmitApplicationRequest(null, "Last slot")).id();

        ConcurrencyOutcome reopenOutcome = runConcurrently(List.of(
                () -> applicationService.acceptApplication(fullCandidate.id(), appId, ownerId),
                () -> rallyService.updateRecruitmentStatus(
                        fullCandidate.id(), ownerId, new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN))
        ));

        assertThat(reopenOutcome.unexpectedErrors()).isEmpty();
        Rally finalRally = rallyRepository.findById(fullCandidate.id()).orElseThrow();
        assertThat(finalRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(finalRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(fullCandidate.id())).hasSize(2);
        assertThatThrownBy(() -> rallyService.updateRecruitmentStatus(
                fullCandidate.id(), ownerId, new UpdateRecruitmentStatusRequest(RecruitmentStatus.OPEN)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("capacity");
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Rally status change and private visibility update serialize with acceptance without stale overwrites")
    void acceptanceRacingWithStatusAndVisibilityChangesSerializesOnPostgres() throws Exception {
        // 1. Accept vs status -> CANCELLED
        for (int round = 0; round < 3; round++) {
            UUID ownerId = registerTestUser("pg-status-owner-" + round);
            UUID applicantId = registerTestUser("pg-status-app-" + round);
            RallyResponse rally = createTestRally(ownerId, "PG Status Race " + round, 3, List.of());
            UUID appId = applicationService.submitApplication(
                    rally.id(), applicantId, new SubmitApplicationRequest(null, "Ready")).id();

            ConcurrencyOutcome outcome = runConcurrently(List.of(
                    () -> applicationService.acceptApplication(rally.id(), appId, ownerId),
                    () -> rallyService.updateStatus(
                            rally.id(), ownerId, new UpdateRallyStatusRequest(RallyStatus.CANCELLED))
            ));

            assertThat(outcome.unexpectedErrors()).isEmpty();
            Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
            Application updatedApp = applicationRepository.findById(appId).orElseThrow();
            int activeMembers = membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id()).size();

            assertThat(updatedRally.getStatus()).isEqualTo(RallyStatus.CANCELLED);
            assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
            assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(activeMembers);
            if (updatedApp.getStatus() == ApplicationStatus.PENDING) {
                assertThat(outcome.conflictCount()).isEqualTo(1);
                assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(1);
            } else {
                assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
            }
        }

        // 2. Accept prior pending application + new submission racing with owner making rally private (isPublic = false)
        UUID ownerId = registerTestUser("pg-vis-owner");
        UUID priorApplicantId = registerTestUser("pg-vis-prior");
        UUID racingApplicantId = registerTestUser("pg-vis-new");
        RallyResponse rally = createTestRally(ownerId, "PG Visibility Race", 4, List.of());
        UUID priorAppId = applicationService.submitApplication(
                rally.id(), priorApplicantId, new SubmitApplicationRequest(null, "Before private")).id();

        UpdateRallyRequest makePrivateReq = new UpdateRallyRequest(
                "PG Visibility Race",
                "PostgreSQL concurrency and partial index verification.",
                RallyCategory.STARTUP,
                4,
                null,
                null,
                false,
                null
        );

        ConcurrencyOutcome visOutcome = runConcurrently(List.of(
                () -> rallyService.updateRally(rally.id(), ownerId, makePrivateReq),
                () -> applicationService.acceptApplication(rally.id(), priorAppId, ownerId),
                () -> applicationService.submitApplication(
                        rally.id(), racingApplicantId, new SubmitApplicationRequest(null, "Racing private"))
        ));

        assertThat(visOutcome.unexpectedErrors()).isEmpty();
        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        int activeMembers = membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id()).size();

        // Neither updateRally nor acceptApplication clobbered the other's committed fields
        assertThat(updatedRally.isPublic()).isFalse();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(activeMembers).isEqualTo(2);
        assertThat(applicationRepository.findById(priorAppId).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.ACCEPTED);

        // Once private, any subsequent submission is forbidden
        UUID postPrivateUser = registerTestUser("pg-vis-after");
        assertThatThrownBy(() -> applicationService.submitApplication(
                rally.id(), postPrivateUser, new SubmitApplicationRequest(null, "After private")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("PostgreSQL 18.4: Shrinking maxMembers and replacing open roles serialize cleanly with concurrent acceptances")
    void acceptanceRacingWithMaxMembersShrinkAndRoleReplacementOnPostgres() throws Exception {
        // 1. Two acceptances racing with shrinking maxMembers from 4 down to 2
        UUID ownerId = registerTestUser("pg-shrink-owner");
        UUID appUser1 = registerTestUser("pg-shrink-u1");
        UUID appUser2 = registerTestUser("pg-shrink-u2");
        RallyResponse rally = createTestRally(ownerId, "PG Shrink MaxMembers", 4, List.of());
        UUID app1 = applicationService.submitApplication(rally.id(), appUser1, new SubmitApplicationRequest(null, "U1")).id();
        UUID app2 = applicationService.submitApplication(rally.id(), appUser2, new SubmitApplicationRequest(null, "U2")).id();

        UpdateRallyRequest shrinkReq = new UpdateRallyRequest(
                "PG Shrink MaxMembers",
                "PostgreSQL concurrency and partial index verification.",
                RallyCategory.STARTUP,
                2,
                null,
                null,
                true,
                null
        );

        ConcurrencyOutcome shrinkOutcome = runConcurrently(List.of(
                () -> rallyService.updateRally(rally.id(), ownerId, shrinkReq),
                () -> applicationService.acceptApplication(rally.id(), app1, ownerId),
                () -> applicationService.acceptApplication(rally.id(), app2, ownerId)
        ));

        assertThat(shrinkOutcome.unexpectedErrors()).isEmpty();
        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        int activeMembers = membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id()).size();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(activeMembers);
        assertThat(updatedRally.getCurrentMemberCount()).isLessThanOrEqualTo(updatedRally.getMaxMembers());
        if (updatedRally.getCurrentMemberCount() == updatedRally.getMaxMembers()) {
            assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        }

        // 2. Acceptance targeting an open role racing with updateRally replacing openRoles (ON DELETE SET NULL + Rally lock)
        for (int round = 0; round < 3; round++) {
            UUID roleOwnerId = registerTestUser("pg-repl-owner-" + round);
            UUID roleApplicantId = registerTestUser("pg-repl-app-" + round);
            RallyResponse roleRally = createTestRally(
                    roleOwnerId,
                    "PG Replace Role " + round,
                    4,
                    List.of(new OpenRoleRequest("Old Role", "Initial", 1, Set.of()))
            );
            UUID oldRoleId = roleRally.openRoles().get(0).id();
            UUID roleAppId = applicationService.submitApplication(
                    roleRally.id(), roleApplicantId, new SubmitApplicationRequest(oldRoleId, "Want old role")).id();

            UpdateRallyRequest replaceRolesReq = new UpdateRallyRequest(
                    "PG Replace Role " + round,
                    "PostgreSQL concurrency and partial index verification.",
                    RallyCategory.STARTUP,
                    4,
                    null,
                    null,
                    true,
                    List.of(new OpenRoleRequest("New Role", "Replaced", 2, Set.of()))
            );

            ConcurrencyOutcome replaceOutcome = runConcurrently(List.of(
                    () -> rallyService.updateRally(roleRally.id(), roleOwnerId, replaceRolesReq),
                    () -> applicationService.acceptApplication(roleRally.id(), roleAppId, roleOwnerId)
            ));

            assertThat(replaceOutcome.unexpectedErrors()).isEmpty();
            assertThat(replaceOutcome.successCount()).isEqualTo(2);
            Rally postReplaceRally = rallyRepository.findById(roleRally.id()).orElseThrow();
            assertThat(postReplaceRally.getCurrentMemberCount()).isEqualTo(2);
            assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(roleRally.id())).hasSize(2);
            List<String> roleTitles = jdbcTemplate.queryForList(
                    "SELECT title FROM open_roles WHERE rally_id = ?", String.class, roleRally.id());
            assertThat(roleTitles).containsExactly("New Role");
        }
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
                    } catch (ConflictException | ForbiddenException ex) {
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
            List<OpenRoleRequest> roles) {
        RallyResponse rally = rallyService.createRally(ownerId, new CreateRallyRequest(
                title,
                "PostgreSQL concurrency and partial index verification.",
                RallyCategory.STARTUP,
                maxMembers,
                null,
                null,
                true,
                roles
        ));
        createdRallyIds.add(rally.id());
        return rally;
    }

    private record ConcurrencyOutcome(int successCount, int conflictCount, List<Throwable> unexpectedErrors) {
    }
}
