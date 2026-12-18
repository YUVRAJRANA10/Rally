package com.rally.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.dto.ChangePasswordRequest;
import com.rally.auth.dto.EmailRequest;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.dto.ResetPasswordRequest;
import com.rally.auth.dto.VerifyEmailRequest;
import com.rally.auth.repository.AuthActionTokenRepository;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.EmailSender;
import com.rally.profile.repository.ProfileRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "rally.auth.email-verification.mode=required"
})
class AuthVerificationAndRecoveryIntegrationTest {

    private static final Pattern OTP_PATTERN = Pattern.compile("(\\d{6})");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EmailSender emailSender;

    @Autowired
    private AuthActionTokenRepository authActionTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setup() {
        reset(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        authActionTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Should enforce email verification when enabled, block unverified login, lock OTP on brute force, and complete reset/change password")
    void fullVerificationAndPasswordRecoveryFlow() throws Exception {
        mockMvc.perform(get("/api/v1/auth/session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailDeliveryConfigured", is(true)))
                .andExpect(jsonPath("$.emailVerificationRequired", is(true)));

        // 1. Register: sends verification email and omits auth cookies when verificationRequired=true
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("verify-user@example.com", "InitialPass123", "Verify Builder"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationRequired", is(true)))
                .andExpect(jsonPath("$.user.emailVerified", is(false)))
                .andReturn();

        assertThat(regRes.getResponse().getCookie("rally_access_token")).isNull();
        assertThat(regRes.getResponse().getCookie("rally_refresh_token")).isNull();

        ArgumentCaptor<String> verifyBodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender, atLeastOnce()).sendEmail(
                eq("verify-user@example.com"), anyString(), verifyBodyCaptor.capture(), anyString());
        String initialCode = extractSixDigitCode(verifyBodyCaptor.getValue());

        // 2. Unverified login with correct password blocked with 403 EMAIL_NOT_VERIFIED
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("verify-user@example.com", "InitialPass123"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("EMAIL_NOT_VERIFIED")));

        // Wrong password still returns 401 without revealing verification status
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("verify-user@example.com", "WrongPass999"))))
                .andExpect(status().isUnauthorized());

        // 3. 5 wrong OTP attempts exhaust token, forcing resend
        String wrongCode = "000000".equals(initialCode) ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/verify-email")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new VerifyEmailRequest("verify-user@example.com", wrongCode))))
                    .andExpect(status().isUnauthorized());
        }
        // Even initial code is now invalidated after 5 failed attempts
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VerifyEmailRequest("verify-user@example.com", initialCode))))
                .andExpect(status().isUnauthorized());

        // 4. Resend fresh verification code and verify email -> sets HttpOnly cookies
        reset(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EmailRequest("verify-user@example.com"))))
                .andExpect(status().isOk());

        ArgumentCaptor<String> resendBodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendEmail(eq("verify-user@example.com"), anyString(), resendBodyCaptor.capture(), anyString());
        String freshCode = extractSixDigitCode(resendBodyCaptor.getValue());

        MvcResult verifyRes = mockMvc.perform(post("/api/v1/auth/verify-email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VerifyEmailRequest("verify-user@example.com", freshCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationRequired", is(false)))
                .andExpect(jsonPath("$.user.emailVerified", is(true)))
                .andReturn();

        Cookie accessCookie = verifyRes.getResponse().getCookie("rally_access_token");
        Cookie refreshCookie = verifyRes.getResponse().getCookie("rally_refresh_token");
        assertThat(accessCookie).isNotNull();
        assertThat(refreshCookie).isNotNull();

        // 5. Change password revokes old refresh token and sets fresh session cookies
        MvcResult changeRes = mockMvc.perform(post("/api/v1/auth/change-password")
                        .cookie(accessCookie)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("InitialPass123", "ChangedPass123"))))
                .andExpect(status().isOk())
                .andReturn();

        Cookie afterChangeRefresh = changeRes.getResponse().getCookie("rally_refresh_token");
        assertThat(afterChangeRefresh).isNotNull();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(refreshCookie)
                        .with(csrf()))
                .andExpect(status().isUnauthorized());

        // 6. Forgot + Reset password revokes existing sessions and authenticates with new password
        reset(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EmailRequest("verify-user@example.com"))))
                .andExpect(status().isOk());

        ArgumentCaptor<String> resetBodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendEmail(eq("verify-user@example.com"), anyString(), resetBodyCaptor.capture(), anyString());
        String resetCode = extractSixDigitCode(resetBodyCaptor.getValue());

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ResetPasswordRequest("verify-user@example.com", resetCode, "ResetFinalPass123"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(afterChangeRefresh)
                        .with(csrf()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("verify-user@example.com", "ResetFinalPass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.emailVerified", is(true)));
    }

    private String extractSixDigitCode(String body) {
        Matcher matcher = OTP_PATTERN.matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
