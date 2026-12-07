package com.rally.auth.service;

import com.rally.auth.domain.User;
import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.LogoutRequest;
import com.rally.auth.dto.RefreshRequest;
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

    private static final String TOKEN_TYPE = "Bearer";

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
        return buildAuthResponse(savedUser, profile.getDisplayName(), refreshToken);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        String displayName = profileService.getDisplayName(user.getId());
        String refreshToken = refreshTokenService.issueRefreshToken(user.getId());
        return buildAuthResponse(user, displayName, refreshToken);
    }

    @Transactional(noRollbackFor = {RefreshTokenReuseException.class, DisabledException.class})
    public AuthResponse refresh(RefreshRequest request) {
        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotateRefreshToken(request.refreshToken());

        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (!user.isActive()) {
            refreshTokenService.revokeAllForUser(user.getId());
            throw new DisabledException("Account is disabled");
        }

        String displayName = profileService.getDisplayName(user.getId());
        return buildAuthResponse(user, displayName, rotated.refreshToken());
    }

    @Transactional
    public void logout(UUID currentUserId, LogoutRequest request) {
        refreshTokenService.revokeOnLogout(currentUserId, request.refreshToken());
    }

    @Transactional(readOnly = true)
    public UserIdentityResponse getCurrentIdentity(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isActive()) {
            throw new DisabledException("Account is disabled");
        }

        String displayName = profileService.getDisplayName(user.getId());
        return new UserIdentityResponse(
                user.getId(),
                user.getEmail(),
                displayName,
                user.getCreatedAt()
        );
    }

    private AuthResponse buildAuthResponse(User user, String displayName, String refreshToken) {
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail());
        long expiresInSeconds = jwtService.getAccessTokenExpirationMs() / 1000;
        UserIdentityResponse identity = new UserIdentityResponse(
                user.getId(),
                user.getEmail(),
                displayName,
                user.getCreatedAt()
        );
        return new AuthResponse(accessToken, refreshToken, TOKEN_TYPE, expiresInSeconds, identity);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
