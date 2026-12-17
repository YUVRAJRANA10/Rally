package com.rally.auth.controller;

import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.CsrfTokenResponse;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.dto.SessionStatusResponse;
import com.rally.auth.dto.UserIdentityResponse;
import com.rally.auth.service.AuthCookieService;
import com.rally.auth.service.AuthService;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookieService;

    public AuthController(AuthService authService, AuthCookieService authCookieService) {
        this.authService = authService;
        this.authCookieService = authCookieService;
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
        Optional<UUID> currentUserId = SecurityUtils.getOptionalCurrentUserId();
        if (currentUserId.isPresent()) {
            try {
                UserIdentityResponse identity = authService.getCurrentIdentity(currentUserId.get());
                return ResponseEntity.ok(new SessionStatusResponse(
                        true,
                        true,
                        identity,
                        csrfToken.getToken()
                ));
            } catch (AuthenticationException | NotFoundException ex) {
                authCookieService.clearAuthCookies(response);
                return ResponseEntity.ok(new SessionStatusResponse(
                        false,
                        false,
                        null,
                        csrfToken.getToken()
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
                csrfToken.getToken()
        ));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response) {
        AuthService.IssuedAuthSession issued = authService.registerSession(request);
        authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(issued.response());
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
