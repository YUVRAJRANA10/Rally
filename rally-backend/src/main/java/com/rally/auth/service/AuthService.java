package com.rally.auth.service;

import com.rally.auth.domain.AuthActionTokenType;
import com.rally.auth.domain.User;
import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.ChangePasswordRequest;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.dto.UserIdentityResponse;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final ProfileService profileService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthActionTokenService authActionTokenService;
    private final MailConfigProperties mailConfig;

    public AuthService(
            UserRepository userRepository,
            ProfileService profileService,
            RefreshTokenService refreshTokenService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this(userRepository, profileService, refreshTokenService, passwordEncoder, jwtService, null, null);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            ProfileService profileService,
            RefreshTokenService refreshTokenService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthActionTokenService authActionTokenService,
            MailConfigProperties mailConfig) {
        this.userRepository = userRepository;
        this.profileService = profileService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authActionTokenService = authActionTokenService;
        this.mailConfig = mailConfig;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        return doRegister(request).response();
    }

    @Transactional
    public IssuedAuthSession registerSession(RegisterRequest request) {
        return doRegister(request);
    }

    @Transactional
    public IssuedAuthSession loginSession(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        if (isVerificationRequired() && !user.isEmailVerified()) {
            throw new ForbiddenException(
                    "Please verify your email address before signing in",
                    "EMAIL_NOT_VERIFIED"
            );
        }

        ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(user.getId());
        return issueSessionForUser(user, summary.displayName(), summary.username(), summary.avatarUrl());
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public IssuedAuthSession verifyEmail(String rawEmail, String rawCode) {
        if (authActionTokenService == null) {
            throw new IllegalStateException("Auth action token service unavailable");
        }
        String normalizedEmail = normalizeEmail(rawEmail);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired verification code"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        authActionTokenService.verifyAndConsumeCode(
                user.getId(),
                com.rally.auth.domain.AuthActionTokenType.EMAIL_VERIFICATION,
                rawCode
        );

        if (!user.isEmailVerified()) {
            user.markEmailVerified();
            userRepository.saveAndFlush(user);
        }

        ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(user.getId());
        return issueSessionForUser(user, summary.displayName(), summary.username(), summary.avatarUrl());
    }

    @Transactional
    public void resendVerificationCode(String rawEmail) {
        if (authActionTokenService == null) {
            return;
        }
        String normalizedEmail = normalizeEmail(rawEmail);
        Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        if (!user.isActive() || user.isEmailVerified()) {
            return;
        }
        var summary = profileService.getIdentitySummary(user.getId());
        authActionTokenService.sendEmailVerificationCode(user.getId(), user.getEmail(), summary.displayName());
    }

    @Transactional
    public void requestPasswordReset(String rawEmail) {
        if (authActionTokenService == null) {
            return;
        }
        String normalizedEmail = normalizeEmail(rawEmail);
        Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        if (!user.isActive()) {
            return;
        }
        var summary = profileService.getIdentitySummary(user.getId());
        authActionTokenService.sendPasswordResetCode(user.getId(), user.getEmail(), summary.displayName());
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public void resetPassword(String rawEmail, String rawCode, String newPassword) {
        if (authActionTokenService == null) {
            throw new IllegalStateException("Auth action token service unavailable");
        }
        String normalizedEmail = normalizeEmail(rawEmail);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired reset code"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        authActionTokenService.verifyAndConsumeCode(
                user.getId(),
                AuthActionTokenType.PASSWORD_RESET,
                rawCode
        );

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        if (!user.isEmailVerified()) {
            user.markEmailVerified();
        }
        userRepository.saveAndFlush(user);
        refreshTokenService.revokeAllForUser(user.getId());
    }

    @Transactional
    public IssuedAuthSession changePassword(UUID currentUserId, ChangePasswordRequest request) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        if (user.hasPassword()) {
            if (!StringUtils.hasText(request.currentPassword())
                    || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
                throw new BadRequestException("Current password is incorrect");
            }
            if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
                throw new BadRequestException("New password must be different from your current password");
            }
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        User saved = userRepository.saveAndFlush(user);
        refreshTokenService.revokeAllForUser(saved.getId());

        ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(saved.getId());
        return issueSessionForUser(saved, summary.displayName(), summary.username(), summary.avatarUrl());
    }

    @Transactional(noRollbackFor = {RefreshTokenReuseException.class, DisabledException.class})
    public IssuedAuthSession refreshSession(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BadCredentialsException("Refresh token is missing");
        }

        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotateRefreshToken(rawRefreshToken);

        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (!user.isActive()) {
            refreshTokenService.revokeAllForUser(user.getId());
            throw new DisabledException("Account is disabled");
        }

        ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(user.getId());
        return buildIssuedSession(
                user, summary.displayName(), summary.username(), summary.avatarUrl(), rotated.refreshToken());
    }

    @Transactional
    public void logout(UUID currentUserId, String rawRefreshToken) {
        refreshTokenService.revokeOnLogout(currentUserId, rawRefreshToken);
    }

    @Transactional
    public void logoutByRefreshToken(String rawRefreshToken) {
        refreshTokenService.revokeByRawTokenIfPresent(rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public UserIdentityResponse getCurrentIdentity(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(user.getId());
        return toIdentityResponse(user, summary.displayName(), summary.username(), summary.avatarUrl());
    }

    private IssuedAuthSession doRegister(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        String normalizedDisplayName = request.displayName().trim();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(normalizedEmail, passwordHash);

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("An account with this email already exists");
        }

        UserProfile profile = profileService.createInitialProfile(savedUser.getId(), normalizedDisplayName);

        if (authActionTokenService != null) {
            authActionTokenService.sendEmailVerificationCode(
                    savedUser.getId(),
                    savedUser.getEmail(),
                    profile.getDisplayName()
            );
        }

        if (isVerificationRequired()) {
            UserIdentityResponse identity = toIdentityResponse(
                    savedUser, profile.getDisplayName(), profile.getUsername(), profile.getAvatarUrl());
            return new IssuedAuthSession(null, null, new AuthResponse(0L, identity, true));
        }

        String refreshToken = refreshTokenService.issueRefreshToken(savedUser.getId());
        return buildIssuedSession(
                savedUser, profile.getDisplayName(), profile.getUsername(), profile.getAvatarUrl(), refreshToken);
    }

    public IssuedAuthSession issueSessionForUser(User user, String displayName, String username) {
        return issueSessionForUser(user, displayName, username, null);
    }

    public IssuedAuthSession issueSessionForUser(
            User user,
            String displayName,
            String username,
            String avatarUrl) {
        String refreshToken = refreshTokenService.issueRefreshToken(user.getId());
        return buildIssuedSession(user, displayName, username, avatarUrl, refreshToken);
    }

    private IssuedAuthSession buildIssuedSession(
            User user,
            String displayName,
            String username,
            String avatarUrl,
            String refreshToken) {
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail());
        long expiresInSeconds = jwtService.getAccessTokenExpirationMs() / 1000;
        UserIdentityResponse identity = toIdentityResponse(user, displayName, username, avatarUrl);
        return new IssuedAuthSession(accessToken, refreshToken, new AuthResponse(expiresInSeconds, identity, false));
    }

    private UserIdentityResponse toIdentityResponse(
            User user,
            String displayName,
            String username,
            String avatarUrl) {
        return new UserIdentityResponse(
                user.getId(),
                user.getEmail(),
                displayName,
                username,
                avatarUrl,
                user.isEmailVerified(),
                user.hasPassword(),
                user.getCreatedAt()
        );
    }

    private boolean isVerificationRequired() {
        return mailConfig != null && mailConfig.isVerificationRequired();
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public record IssuedAuthSession(String accessToken, String refreshToken, AuthResponse response) {
    }
}
