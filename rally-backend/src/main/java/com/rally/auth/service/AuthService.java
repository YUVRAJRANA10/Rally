package com.rally.auth.service;

import com.rally.auth.domain.User;
import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.dto.UserIdentityResponse;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.security.JwtService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final ProfileService profileService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            ProfileService profileService,
            RefreshTokenService refreshTokenService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.profileService = profileService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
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

        ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(user.getId());
        return issueSessionForUser(user, summary.displayName(), summary.username());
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
        return buildIssuedSession(user, summary.displayName(), summary.username(), rotated.refreshToken());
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
        return new UserIdentityResponse(
                user.getId(),
                user.getEmail(),
                summary.displayName(),
                summary.username(),
                user.getCreatedAt()
        );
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
        String refreshToken = refreshTokenService.issueRefreshToken(savedUser.getId());
        return buildIssuedSession(savedUser, profile.getDisplayName(), profile.getUsername(), refreshToken);
    }

    public IssuedAuthSession issueSessionForUser(User user, String displayName, String username) {
        String refreshToken = refreshTokenService.issueRefreshToken(user.getId());
        return buildIssuedSession(user, displayName, username, refreshToken);
    }

    private IssuedAuthSession buildIssuedSession(User user, String displayName, String username, String refreshToken) {
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail());
        long expiresInSeconds = jwtService.getAccessTokenExpirationMs() / 1000;
        UserIdentityResponse identity = new UserIdentityResponse(
                user.getId(),
                user.getEmail(),
                displayName,
                username,
                user.getCreatedAt()
        );
        return new IssuedAuthSession(accessToken, refreshToken, new AuthResponse(expiresInSeconds, identity));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public record IssuedAuthSession(String accessToken, String refreshToken, AuthResponse response) {
    }
}
