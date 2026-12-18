package com.rally.auth.controller;

import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.ChangePasswordRequest;
import com.rally.auth.dto.CsrfTokenResponse;
import com.rally.auth.dto.EmailRequest;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.MessageResponse;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.dto.ResetPasswordRequest;
import com.rally.auth.dto.SessionStatusResponse;
import com.rally.auth.dto.UserIdentityResponse;
import com.rally.auth.dto.VerifyEmailRequest;
import com.rally.auth.service.AuthCookieService;
import com.rally.auth.service.AuthService;
import com.rally.auth.service.EmailSender;
import com.rally.auth.service.MailConfigProperties;
import com.rally.media.service.CloudinaryConfigProperties;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookieService;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider;
    private final ObjectProvider<MailConfigProperties> mailConfigProvider;
    private final ObjectProvider<EmailSender> emailSenderProvider;
    private final ObjectProvider<CloudinaryConfigProperties> cloudinaryConfigProvider;

    public AuthController(
            AuthService authService,
            AuthCookieService authCookieService,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider,
            ObjectProvider<MailConfigProperties> mailConfigProvider,
            ObjectProvider<EmailSender> emailSenderProvider,
            ObjectProvider<CloudinaryConfigProperties> cloudinaryConfigProvider) {
        this.authService = authService;
        this.authCookieService = authCookieService;
        this.clientRegistrationProvider = clientRegistrationProvider;
        this.mailConfigProvider = mailConfigProvider;
        this.emailSenderProvider = emailSenderProvider;
        this.cloudinaryConfigProvider = cloudinaryConfigProvider;
    }

    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok(new CsrfTokenResponse(
                csrfToken.getHeaderName(),
                csrfToken.getParameterName(),
                csrfToken.getToken()
        ));
    }

    @GetMapping("/session")
    public ResponseEntity<SessionStatusResponse> session(
            HttpServletRequest request,
            HttpServletResponse response,
            CsrfToken csrfToken) {
        List<String> oauthProviders = enabledOAuthProviders();
        MailConfigProperties mailConfig = mailConfigProvider.getIfAvailable();
        EmailSender emailSender = emailSenderProvider.getIfAvailable();
        CloudinaryConfigProperties cloudinaryConfig = cloudinaryConfigProvider.getIfAvailable();
        boolean emailConfigured = (emailSender != null && emailSender.isConfigured())
                || (mailConfig != null && mailConfig.isConfigured());
        boolean verificationRequired = mailConfig != null && mailConfig.isVerificationRequired();
        boolean mediaUploadConfigured = cloudinaryConfig != null && cloudinaryConfig.isConfigured();

        Optional<UUID> currentUserId = SecurityUtils.getOptionalCurrentUserId();
        if (currentUserId.isPresent()) {
            try {
                UserIdentityResponse identity = authService.getCurrentIdentity(currentUserId.get());
                return ResponseEntity.ok(new SessionStatusResponse(
                        true,
                        true,
                        identity,
                        csrfToken.getToken(),
                        oauthProviders,
                        emailConfigured,
                        verificationRequired,
                        mediaUploadConfigured
                ));
            } catch (AuthenticationException | NotFoundException ex) {
                authCookieService.clearAuthCookies(response);
                return ResponseEntity.ok(new SessionStatusResponse(
                        false,
                        false,
                        null,
                        csrfToken.getToken(),
                        oauthProviders,
                        emailConfigured,
                        verificationRequired,
                        mediaUploadConfigured
                ));
            }
        }

        String refreshCookie = authCookieService.extractCookieValue(
                request,
                authCookieService.getRefreshCookieName()
        );
        boolean canRefresh = StringUtils.hasText(refreshCookie);
        if (!canRefresh && StringUtils.hasText(authCookieService.extractCookieValue(
                request, authCookieService.getAccessCookieName()))) {
            authCookieService.clearAuthCookies(response);
        }
        return ResponseEntity.ok(new SessionStatusResponse(
                false,
                canRefresh,
                null,
                csrfToken.getToken(),
                oauthProviders,
                emailConfigured,
                verificationRequired,
                mediaUploadConfigured
        ));
    }

    private List<String> enabledOAuthProviders() {
        ClientRegistrationRepository repo = clientRegistrationProvider.getIfAvailable();
        if (repo != null && repo.findByRegistrationId("google") != null) {
            return List.of("google");
        }
        return List.of();
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response) {
        AuthService.IssuedAuthSession issued = authService.registerSession(request);
        if (issued.accessToken() != null && issued.refreshToken() != null) {
            authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(issued.response());
    }

    @PostMapping("/verify-email")
    public ResponseEntity<AuthResponse> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request,
            HttpServletResponse response) {
        AuthService.IssuedAuthSession issued = authService.verifyEmail(request.email(), request.code());
        authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
        return ResponseEntity.ok(issued.response());
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<MessageResponse> resendVerification(@Valid @RequestBody EmailRequest request) {
        authService.resendVerificationCode(request.email());
        return ResponseEntity.ok(new MessageResponse(
                "If an unverified account exists for that email, a fresh verification code has been sent."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody EmailRequest request) {
        authService.requestPasswordReset(request.email());
        return ResponseEntity.ok(new MessageResponse(
                "If an active account exists for that email, a password reset code has been sent."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletResponse response) {
        authService.resetPassword(request.email(), request.code(), request.newPassword());
        authCookieService.clearAuthCookies(response);
        return ResponseEntity.ok(new MessageResponse(
                "Your password has been updated. Please sign in with your new password."));
    }

    @PostMapping("/change-password")
    public ResponseEntity<AuthResponse> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletResponse response) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        AuthService.IssuedAuthSession issued = authService.changePassword(currentUserId, request);
        authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
        return ResponseEntity.ok(issued.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response) {
        AuthService.IssuedAuthSession issued = authService.loginSession(request);
        authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
        return ResponseEntity.ok(issued.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            HttpServletRequest request,
            HttpServletResponse response) {
        String refreshToken = authCookieService.extractCookieValue(
                request,
                authCookieService.getRefreshCookieName()
        );
        if (!StringUtils.hasText(refreshToken)) {
            authCookieService.clearAuthCookies(response);
            throw new BadCredentialsException("Refresh token is missing");
        }

        try {
            AuthService.IssuedAuthSession issued = authService.refreshSession(refreshToken);
            authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
            return ResponseEntity.ok(issued.response());
        } catch (AuthenticationException ex) {
            authCookieService.clearAuthCookies(response);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response) {
        String refreshToken = authCookieService.extractCookieValue(
                request,
                authCookieService.getRefreshCookieName()
        );
        Optional<UUID> currentUserId = SecurityUtils.getOptionalCurrentUserId();

        try {
            if (StringUtils.hasText(refreshToken)) {
                if (currentUserId.isPresent()) {
                    authService.logout(currentUserId.get(), refreshToken);
                } else {
                    authService.logoutByRefreshToken(refreshToken);
                }
            }
        } finally {
            authCookieService.clearAuthCookies(response);
        }

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserIdentityResponse> me() {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        UserIdentityResponse identity = authService.getCurrentIdentity(currentUserId);
        return ResponseEntity.ok(identity);
    }
}
