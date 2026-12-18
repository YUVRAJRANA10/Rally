package com.rally.auth.service;

import com.rally.auth.domain.OAuthProvider;
import com.rally.auth.domain.User;
import com.rally.auth.domain.UserOAuthAccount;
import com.rally.auth.repository.UserOAuthAccountRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.ConflictException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Optional;

@Service
public class OAuth2AuthService {

    private final UserRepository userRepository;
    private final UserOAuthAccountRepository userOAuthAccountRepository;
    private final ProfileService profileService;
    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    public OAuth2AuthService(
            UserRepository userRepository,
            UserOAuthAccountRepository userOAuthAccountRepository,
            ProfileService profileService,
            AuthService authService) {
        this(userRepository, userOAuthAccountRepository, profileService, authService, null);
    }

    @Autowired
    public OAuth2AuthService(
            UserRepository userRepository,
            UserOAuthAccountRepository userOAuthAccountRepository,
            ProfileService profileService,
            AuthService authService,
            RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.userOAuthAccountRepository = userOAuthAccountRepository;
        this.profileService = profileService;
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * Signs in or registers a user authenticated via Google OAuth 2.0.
     * Verified emails link safely onto verified Rally accounts, while unverified pre-existing
     * password credentials are cleared so an unverified registration cannot pre-hijack OAuth login.
     */
    @Transactional(noRollbackFor = DisabledException.class)
    public AuthService.IssuedAuthSession authenticateGoogleUser(
            String providerSubject,
            String rawEmail,
            boolean emailVerified,
            String rawName,
            String rawAvatarUrl) {

        if (!StringUtils.hasText(providerSubject)) {
            throw new BadCredentialsException("Missing Google account identifier");
        }
        String subject = providerSubject.trim();

        Optional<UserOAuthAccount> linkedAccount = userOAuthAccountRepository
                .findByProviderAndProviderUserId(OAuthProvider.GOOGLE, subject);

        if (linkedAccount.isPresent()) {
            User existingUser = userRepository.findById(linkedAccount.get().getUserId())
                    .orElseThrow(() -> new BadCredentialsException("Linked user account not found"));

            if (!existingUser.isActive()) {
                throw new DisabledException("Account is disabled");
            }
            if (!existingUser.isEmailVerified() && emailVerified) {
                existingUser.markEmailVerified();
                userRepository.saveAndFlush(existingUser);
            }

            ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(existingUser.getId());
            return authService.issueSessionForUser(
                    existingUser, summary.displayName(), summary.username(), summary.avatarUrl());
        }

        if (!emailVerified || !StringUtils.hasText(rawEmail)) {
            throw new BadCredentialsException("A verified Google email address is required");
        }

        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.length() > 254) {
            throw new BadCredentialsException("Google email exceeds maximum allowed length");
        }

        Optional<User> existingByEmail = userRepository.findByEmail(normalizedEmail);
        if (existingByEmail.isPresent()) {
            User existingUser = existingByEmail.get();
            if (!existingUser.isActive()) {
                throw new DisabledException("Account is disabled");
            }
            if (userOAuthAccountRepository.existsByUserIdAndProvider(existingUser.getId(), OAuthProvider.GOOGLE)) {
                throw new ConflictException("Another Google account is already linked to this Rally account");
            }
            if (!existingUser.isEmailVerified()) {
                // Prevent pre-hijacking: wipe unverified password credentials and active sessions.
                existingUser.clearPasswordForVerifiedOAuth();
                userRepository.saveAndFlush(existingUser);
                if (refreshTokenService != null) {
                    refreshTokenService.revokeAllForUser(existingUser.getId());
                }
            }
            saveOAuthLink(existingUser.getId(), subject, normalizedEmail);
            ProfileService.IdentityProfileSummary summary = profileService.getIdentitySummary(existingUser.getId());
            return authService.issueSessionForUser(
                    existingUser, summary.displayName(), summary.username(), summary.avatarUrl());
        }

        String displayName = resolveDisplayName(rawName, normalizedEmail);
        User createdUser = userRepository.saveAndFlush(User.createOAuthUser(normalizedEmail));
        UserProfile profile = profileService.createInitialProfile(createdUser.getId(), displayName, rawAvatarUrl);
        saveOAuthLink(createdUser.getId(), subject, normalizedEmail);

        return authService.issueSessionForUser(
                createdUser, profile.getDisplayName(), profile.getUsername(), profile.getAvatarUrl());
    }

    private void saveOAuthLink(java.util.UUID userId, String subject, String email) {
        try {
            userOAuthAccountRepository.saveAndFlush(
                    new UserOAuthAccount(userId, OAuthProvider.GOOGLE, subject, email)
            );
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("This Google account cannot be linked right now");
        }
    }

    private String resolveDisplayName(String rawName, String normalizedEmail) {
        String candidate = StringUtils.hasText(rawName)
                ? rawName.trim().replaceAll("\\s+", " ")
                : "";

        if (candidate.length() < 2) {
            int atIndex = normalizedEmail.indexOf('@');
            String localPart = atIndex > 0 ? normalizedEmail.substring(0, atIndex) : normalizedEmail;
            candidate = localPart.length() >= 2 ? localPart : "Builder";
        }
        return candidate.length() > 80 ? candidate.substring(0, 80).trim() : candidate;
    }
}
