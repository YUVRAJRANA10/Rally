package com.rally.recruitment;

import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.AuthService;
import com.rally.membership.repository.MembershipRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.profile.repository.SkillRepository;
import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.repository.OpenRoleRepository;
import com.rally.rally.repository.RallyRepository;
import com.rally.rally.service.RallyService;
import com.rally.recruitment.dto.ApplicationResponse;
import com.rally.recruitment.dto.SubmitApplicationRequest;
import com.rally.recruitment.repository.ApplicationRepository;
import com.rally.workspace.repository.ActivityRepository;
import com.rally.recruitment.service.ApplicationService;
import com.rally.shared.exception.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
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

@SpringBootTest
@ActiveProfiles("test")
class ApplicationConcurrencyTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private RallyService rallyService;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private OpenRoleRepository openRoleRepository;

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
        activityRepository.deleteAll();
        applicationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
        skillRepository.deleteAll();
    }

    @Test
    @DisplayName("Should allow only one acceptance when 5 concurrent acceptances race for last rally slot")
    void concurrentAcceptancesRespectRallyCapacity() throws Exception {
        UUID ownerId = registerUser("owner-conc@example.com", "Owner");
        RallyResponse rally = rallyService.createRally(ownerId, new CreateRallyRequest(
                "Small Squad",
                "Capacity bound concurrency verification.",
                RallyCategory.STARTUP,
                2,
                null,
                null,
                true,
                List.of()
        ));

        int applicantCount = 5;
        List<UUID> applicationIds = new ArrayList<>();
        for (int i = 0; i < applicantCount; i++) {
            UUID applicantId = registerUser("app-" + i + "@example.com", "Applicant " + i);
            ApplicationResponse app = applicationService.submitApplication(
                    rally.id(), applicantId, new SubmitApplicationRequest(null, "Joining"));
            applicationIds.add(app.id());
        }

        ConcurrencyOutcome outcome = runConcurrentAccepts(rally.id(), ownerId, applicationIds);

        assertThat(outcome.successCount()).isEqualTo(1);
        assertThat(outcome.conflictCount()).isEqualTo(4);
        assertThat(outcome.unexpectedErrors()).isEmpty();

        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.CLOSED);
        assertThat(membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rally.id())).hasSize(2);
    }

    @Test
    @DisplayName("Should allow only one acceptance when 2 concurrent acceptances race for a 1-slot open role")
    void concurrentAcceptancesRespectOpenRoleCapacity() throws Exception {
        UUID ownerId = registerUser("owner-role-conc@example.com", "Owner");
        RallyResponse rally = rallyService.createRally(ownerId, new CreateRallyRequest(
                "Role Capacity Squad",
                "Verifying open role slot pessimistic locking.",
                RallyCategory.HACKATHON,
                5,
                null,
                null,
                true,
                List.of(new OpenRoleRequest("Designer", "UI/UX", 1, Set.of()))
        ));
        UUID roleId = rally.openRoles().get(0).id();

        UUID applicantA = registerUser("designer-a@example.com", "Designer A");
        UUID applicantB = registerUser("designer-b@example.com", "Designer B");
        UUID appA = applicationService.submitApplication(
                rally.id(), applicantA, new SubmitApplicationRequest(roleId, "Portfolio A")).id();
        UUID appB = applicationService.submitApplication(
                rally.id(), applicantB, new SubmitApplicationRequest(roleId, "Portfolio B")).id();

        ConcurrencyOutcome outcome = runConcurrentAccepts(rally.id(), ownerId, List.of(appA, appB));

        assertThat(outcome.successCount()).isEqualTo(1);
        assertThat(outcome.conflictCount()).isEqualTo(1);
        assertThat(outcome.unexpectedErrors()).isEmpty();

        OpenRole updatedRole = openRoleRepository.findByIdAndRallyId(roleId, rally.id()).orElseThrow();
        assertThat(updatedRole.getSlotsFilled()).isEqualTo(1);

        Rally updatedRally = rallyRepository.findById(rally.id()).orElseThrow();
        assertThat(updatedRally.getCurrentMemberCount()).isEqualTo(2);
        assertThat(updatedRally.getRecruitmentStatus()).isEqualTo(RecruitmentStatus.OPEN);
    }

    private ConcurrencyOutcome runConcurrentAccepts(UUID rallyId, UUID ownerId, List<UUID> applicationIds)
            throws Exception {
        int threads = applicationIds.size();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();
        List<Throwable> unexpectedErrors = java.util.Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (UUID appId : applicationIds) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        applicationService.acceptApplication(rallyId, appId, ownerId);
                        successCount.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflictCount.incrementAndGet();
                    } catch (Throwable t) {
                        unexpectedErrors.add(t);
                    }
                }));
            }

            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            for (Future<?> f : futures) {
                f.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        return new ConcurrencyOutcome(successCount.get(), conflictCount.get(), unexpectedErrors);
    }

    private UUID registerUser(String email, String displayName) {
        AuthResponse response = authService.register(new RegisterRequest(email, "SecurePass123!", displayName));
        return response.user().id();
    }

    private record ConcurrencyOutcome(int successCount, int conflictCount, List<Throwable> unexpectedErrors) {
    }
}
