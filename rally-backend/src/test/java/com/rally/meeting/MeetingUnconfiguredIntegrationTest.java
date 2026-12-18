package com.rally.meeting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.membership.repository.MembershipRepository;
import com.rally.meeting.repository.MeetingRepository;
import com.rally.profile.repository.ProfileRepository;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.repository.RallyRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MeetingUnconfiguredIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MeetingRepository meetingRepository;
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

    @BeforeEach
    @AfterEach
    void cleanUp() {
        meetingRepository.deleteAll();
        membershipRepository.deleteAll();
        rallyRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should boot cleanly when LiveKit env vars are unset and return 503 on start")
    void reportsUnconfiguredAndReturnsServiceUnavailable() throws Exception {
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("unconf-owner@example.com", "Password123!", "Owner"))))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie[] cookies = regRes.getResponse().getCookies();

        CreateRallyRequest req = new CreateRallyRequest(
                "Unconfigured Meet",
                "Verifying graceful fallback when LiveKit is unconfigured.",
                RallyCategory.OPEN_SOURCE,
                4,
                null,
                null,
                true,
                List.of()
        );
        MvcResult rallyRes = mockMvc.perform(post("/api/v1/rallies")
                        .cookie(cookies)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode rallyJson = objectMapper.readTree(rallyRes.getResponse().getContentAsString());
        String rallyId = rallyJson.get("id").asText();

        mockMvc.perform(get("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(cookies))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.livekitConfigured", is(false)))
                .andExpect(jsonPath("$.history", org.hamcrest.Matchers.hasSize(0)));

        mockMvc.perform(post("/api/v1/rallies/{rallyId}/meetings", rallyId)
                        .cookie(cookies)
                        .with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error", is("MEETINGS_NOT_CONFIGURED")));
    }
}
