package com.rally.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.AuthActionTokenRepository;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.github.dto.GitHubRepoOverviewResponse;
import com.rally.github.service.GitHubApiClient;
import com.rally.membership.repository.MembershipRepository;
import com.rally.notification.repository.NotificationRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.UpdateRallyGithubRequest;
import com.rally.rally.repository.RallyRepository;
import com.rally.recruitment.dto.SendInvitationRequest;
import com.rally.recruitment.repository.InvitationRepository;
import com.rally.workspace.repository.ActivityRepository;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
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
class GitHubWorkspaceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GitHubApiClient gitHubApiClient;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private RallyRepository rallyRepository;

    @Autowired
    private AuthActionTokenRepository authActionTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        reset(gitHubApiClient);
        activityRepository.deleteAll();
        notificationRepository.deleteAll();
        invitationRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        authActionTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should enforce member/owner auth, validate GitHub URLs, serve cached feed, and allow refresh/unlink")
    void githubWorkspaceFeedLifecycle() throws Exception {
        AuthPair owner = registerUser("gh-owner@example.com", "GH Owner");
        AuthPair member = registerUser("gh-member@example.com", "GH Member");
        AuthPair outsider = registerUser("gh-outsider@example.com", "GH Outsider");

        String rallyId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRallyRequest(
                                "CrossSense GitHub",
                                "Collaborative workspace with GitHub linkage.",
                                RallyCategory.STARTUP,
                                5,
                                null,
                                null,
                                true,
                                List.of()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        String inviteId = objectMapper.readTree(mockMvc.perform(post("/api/v1/rallies/" + rallyId + "/invitations")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SendInvitationRequest(member.userId(), null, "Join GH squad", null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/v1/invitations/" + inviteId + "/accept")
                        .with(csrf())
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk());

        // Outsider blocked from reading feed; member blocked from modifying linked repo
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/github")
                        .cookie(outsider.accessCookie()))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/github")
                        .with(csrf())
                        .cookie(member.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyGithubRequest("https://github.com/acme/repo"))))
                .andExpect(status().isForbidden());

        // Unlinked rally initially returns linked=false
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/github")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked", is(false)));

        // Non-GitHub host rejected with 400
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/github")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyGithubRequest("https://gitlab.com/acme/repo"))))
                .andExpect(status().isBadRequest());

        String slug = "yuvraj-singh/cross-sense-" + UUID.randomUUID().toString().substring(0, 6);
        when(gitHubApiClient.fetchRepositoryOverview(slug)).thenReturn(new GitHubRepoOverviewResponse(
                true,
                slug,
                "https://github.com/" + slug,
                false,
                true,
                null,
                slug,
                "Assistive sensory web companion",
                "https://github.com/" + slug,
                "main",
                42,
                7,
                2,
                false,
                "TypeScript",
                Map.of("TypeScript", 85000L, "Java", 15000L),
                Instant.now(),
                List.of(new GitHubRepoOverviewResponse.GitHubCommitItem(
                        "abc123456789", "abc1234", "Add live transcription view", "Yuvraj", null, Instant.now(),
                        "https://github.com/" + slug + "/commit/abc1234")),
                List.of(new GitHubRepoOverviewResponse.GitHubPullRequestItem(
                        12, "Improve WCAG contrast", "open", false, "yuvraj", null, Instant.now(),
                        "https://github.com/" + slug + "/pull/12")),
                List.of(new GitHubRepoOverviewResponse.GitHubIssueItem(
                        19, "Add offline audio fallback", "open", List.of("enhancement"), "yuvraj", Instant.now(),
                        "https://github.com/" + slug + "/issues/19"))
        ));

        // Owner links repo with .git suffix and trailing slash -> normalized
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/github")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateRallyGithubRequest("https://github.com/" + slug + ".git/"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.githubRepoUrl", is("https://github.com/" + slug)));

        // Member fetches overview twice without refresh -> cached (API called once)
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/github")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked", is(true)))
                .andExpect(jsonPath("$.accessible", is(true)))
                .andExpect(jsonPath("$.repoSlug", is(slug)))
                .andExpect(jsonPath("$.stars", is(42)))
                .andExpect(jsonPath("$.openIssues[0].title", is("Add offline audio fallback")));

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/github")
                        .cookie(owner.accessCookie()))
                .andExpect(status().isOk());

        verify(gitHubApiClient, times(1)).fetchRepositoryOverview(slug);

        // Forced refresh bypasses cache
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/github?refresh=true")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk());

        verify(gitHubApiClient, times(2)).fetchRepositoryOverview(slug);

        // Activity log includes GITHUB_REPO_UPDATED
        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/activity")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].eventType", hasItem("GITHUB_REPO_UPDATED")));

        // Owner unlinks repo
        mockMvc.perform(patch("/api/v1/rallies/" + rallyId + "/github")
                        .with(csrf())
                        .cookie(owner.accessCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRallyGithubRequest(""))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.githubRepoUrl").doesNotExist());

        mockMvc.perform(get("/api/v1/rallies/" + rallyId + "/github")
                        .cookie(member.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked", is(false)));
    }

    private AuthPair registerUser(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, "SecurePass123!", displayName))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return new AuthPair(
                UUID.fromString(json.get("user").get("id").asText()),
                res.getResponse().getCookie("rally_access_token")
        );
    }

    private record AuthPair(UUID userId, Cookie accessCookie) {
    }
}
