package com.rally.auth;

import com.rally.auth.domain.OAuthProvider;
import com.rally.auth.domain.User;
import com.rally.auth.domain.UserOAuthAccount;
import com.rally.auth.dto.AuthResponse;
import com.rally.auth.dto.UserIdentityResponse;
import com.rally.auth.repository.UserOAuthAccountRepository;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.AuthService;
import com.rally.auth.service.OAuth2AuthService;
import com.rally.auth.service.RefreshTokenService;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.ConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserOAuthAccountRepository oauthAccountRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private AuthService authService;

    @Mock
    private RefreshTokenService refreshTokenService;

    private OAuth2AuthService oauth2AuthService;

    @BeforeEach
    void setUp() {
        oauth2AuthService = new OAuth2AuthService(
                userRepository, oauthAccountRepository, profileService, authService, refreshTokenService);
    }

    @Test
    @DisplayName("Should create passwordless user, initial profile with handle, and link Google account on first login")
    void firstTimeGoogleSignUp() {
        UUID userId = UUID.randomUUID();
        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "google-sub-1"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("yuvraj@example.com")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", userId);
            ReflectionTestUtils.setField(u, "createdAt", Instant.now());
            return u;
        });

        UserProfile createdProfile = new UserProfile(userId, "Yuvraj Singh", "yuvraj-singh");
        createdProfile.setAvatarUrl("https://lh3.googleusercontent.com/avatar.png");
        when(profileService.createInitialProfile(
                userId, "Yuvraj Singh", "https://lh3.googleusercontent.com/avatar.png"))
                .thenReturn(createdProfile);

        AuthService.IssuedAuthSession expectedSession = new AuthService.IssuedAuthSession(
                "jwt-access",
                "opaque-refresh",
                new AuthResponse(900L, new UserIdentityResponse(
                        userId, "yuvraj@example.com", "Yuvraj Singh", "yuvraj-singh", Instant.now()))
        );
        when(authService.issueSessionForUser(
                any(User.class), eq("Yuvraj Singh"), eq("yuvraj-singh"), eq("https://lh3.googleusercontent.com/avatar.png")))
                .thenReturn(expectedSession);

        AuthService.IssuedAuthSession session = oauth2AuthService.authenticateGoogleUser(
                "google-sub-1",
                " Yuvraj@Example.com ",
                true,
                "Yuvraj Singh",
                "https://lh3.googleusercontent.com/avatar.png"
        );

        assertThat(session.accessToken()).isEqualTo("jwt-access");
        assertThat(session.response().user().username()).isEqualTo("yuvraj-singh");
        verify(oauthAccountRepository).saveAndFlush(any(UserOAuthAccount.class));
    }

    @Test
    @DisplayName("Should auto-link verified Google login onto a verified password account without wiping password")
    void autoLinkExistingVerifiedAccount() {
        UUID userId = UUID.randomUUID();
        User existing = new User("alice@example.com", "$2a$12$hashed");
        existing.markEmailVerified();
        ReflectionTestUtils.setField(existing, "id", userId);
        ReflectionTestUtils.setField(existing, "createdAt", Instant.now());

        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "google-sub-alice"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(existing));
        when(oauthAccountRepository.existsByUserIdAndProvider(userId, OAuthProvider.GOOGLE)).thenReturn(false);
        when(profileService.getIdentitySummary(userId))
                .thenReturn(new ProfileService.IdentityProfileSummary("Alice Builder", "alice-builder"));

        AuthService.IssuedAuthSession expectedSession = new AuthService.IssuedAuthSession(
                "jwt-access",
                "opaque-refresh",
                new AuthResponse(900L, new UserIdentityResponse(
                        userId, "alice@example.com", "Alice Builder", "alice-builder", Instant.now()))
        );
        when(authService.issueSessionForUser(existing, "Alice Builder", "alice-builder", null))
                .thenReturn(expectedSession);

        AuthService.IssuedAuthSession session = oauth2AuthService.authenticateGoogleUser(
                "google-sub-alice", "alice@example.com", true, "Alice", null);

        assertThat(session.response().user().id()).isEqualTo(userId);
        assertThat(existing.getPasswordHash()).isEqualTo("$2a$12$hashed");
        verify(refreshTokenService, org.mockito.Mockito.never()).revokeAllForUser(userId);
        verify(oauthAccountRepository).saveAndFlush(any(UserOAuthAccount.class));
    }

    @Test
    @DisplayName("Should wipe unverified password credentials and revoke sessions when verified Google OAuth claims an unverified email")
    void preHijackProtectionClearsUnverifiedPassword() {
        UUID userId = UUID.randomUUID();
        User unverifiedStub = new User("target@example.com", "$2a$12$attackerHash");
        ReflectionTestUtils.setField(unverifiedStub, "id", userId);

        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "google-sub-target"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("target@example.com")).thenReturn(Optional.of(unverifiedStub));
        when(oauthAccountRepository.existsByUserIdAndProvider(userId, OAuthProvider.GOOGLE)).thenReturn(false);
        when(userRepository.saveAndFlush(unverifiedStub)).thenReturn(unverifiedStub);
        when(profileService.getIdentitySummary(userId))
                .thenReturn(new ProfileService.IdentityProfileSummary("Real Owner", "real-owner"));

        AuthService.IssuedAuthSession expectedSession = new AuthService.IssuedAuthSession(
                "jwt-access",
                "opaque-refresh",
                new AuthResponse(900L, new UserIdentityResponse(
                        userId, "target@example.com", "Real Owner", "real-owner", Instant.now()))
        );
        when(authService.issueSessionForUser(unverifiedStub, "Real Owner", "real-owner", null))
                .thenReturn(expectedSession);

        AuthService.IssuedAuthSession session = oauth2AuthService.authenticateGoogleUser(
                "google-sub-target", "target@example.com", true, "Real Owner", null);

        assertThat(session.response().user().id()).isEqualTo(userId);
        assertThat(unverifiedStub.getPasswordHash()).isNull();
        assertThat(unverifiedStub.isEmailVerified()).isTrue();
        verify(refreshTokenService).revokeAllForUser(userId);
        verify(oauthAccountRepository).saveAndFlush(any(UserOAuthAccount.class));
    }

    @Test
    @DisplayName("Should reject unverified Google email, disabled user, or conflicting Google link")
    void rejectsUnverifiedDisabledOrConflicting() {
        assertThatThrownBy(() -> oauth2AuthService.authenticateGoogleUser(
                "sub-1", "alice@example.com", false, "Alice", null))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("verified");

        UUID disabledId = UUID.randomUUID();
        User disabled = User.createOAuthUser("disabled@example.com");
        disabled.setActive(false);
        ReflectionTestUtils.setField(disabled, "id", disabledId);

        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "sub-disabled"))
                .thenReturn(Optional.of(new UserOAuthAccount(disabledId, OAuthProvider.GOOGLE, "sub-disabled", "disabled@example.com")));
        when(userRepository.findById(disabledId)).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> oauth2AuthService.authenticateGoogleUser(
                "sub-disabled", "disabled@example.com", true, "Disabled", null))
                .isInstanceOf(DisabledException.class);

        UUID existingId = UUID.randomUUID();
        User linkedUser = new User("linked@example.com", null);
        ReflectionTestUtils.setField(linkedUser, "id", existingId);

        when(oauthAccountRepository.findByProviderAndProviderUserId(OAuthProvider.GOOGLE, "sub-different"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("linked@example.com")).thenReturn(Optional.of(linkedUser));
        when(oauthAccountRepository.existsByUserIdAndProvider(existingId, OAuthProvider.GOOGLE)).thenReturn(true);

        assertThatThrownBy(() -> oauth2AuthService.authenticateGoogleUser(
                "sub-different", "linked@example.com", true, "Other", null))
                .isInstanceOf(ConflictException.class);
    }
}
