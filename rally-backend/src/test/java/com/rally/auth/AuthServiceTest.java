package com.rally.auth;

import com.rally.auth.domain.User;
import com.rally.auth.dto.LoginRequest;
import com.rally.auth.dto.RegisterRequest;
import com.rally.auth.dto.UserIdentityResponse;
import com.rally.auth.repository.UserRepository;
import com.rally.auth.service.AuthService;
import com.rally.auth.service.RefreshTokenService;
import com.rally.profile.domain.UserProfile;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private RefreshTokenService refreshTokenService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService(
                "cmFsbHktdGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5ISE=",
                900_000L,
                2_592_000_000L
        );
        authService = new AuthService(userRepository, profileService, refreshTokenService, passwordEncoder, jwtService);
    }

    @Test
    @DisplayName("Should normalize email, hash password, create profile, and return tokens on register")
    void registerSuccess() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            ReflectionTestUtils.setField(u, "id", userId);
            ReflectionTestUtils.setField(u, "createdAt", Instant.now());
            return u;
        });
        when(profileService.createInitialProfile(userId, "Alice")).thenReturn(new UserProfile(userId, "Alice", "alice"));
        when(refreshTokenService.issueRefreshToken(userId)).thenReturn("opaque-refresh-token");

        AuthService.IssuedAuthSession issued = authService.registerSession(
                new RegisterRequest("  Alice@Example.com ", "StrongPass123", " Alice "));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        User saved = userCaptor.getValue();

        assertThat(saved.getEmail()).isEqualTo("alice@example.com");
        assertThat(saved.getPasswordHash()).isNotEqualTo("StrongPass123");
        assertThat(passwordEncoder.matches("StrongPass123", saved.getPasswordHash())).isTrue();

        verify(profileService).createInitialProfile(userId, "Alice");
        verify(refreshTokenService).issueRefreshToken(userId);
        assertThat(issued.accessToken()).isNotBlank();
        assertThat(issued.refreshToken()).isEqualTo("opaque-refresh-token");
        assertThat(issued.response().expiresIn()).isEqualTo(900L);
        assertThat(issued.response().user().id()).isEqualTo(userId);
        assertThat(issued.response().user().email()).isEqualTo("alice@example.com");
        assertThat(issued.response().user().displayName()).isEqualTo("Alice");
        assertThat(issued.response().user().username()).isEqualTo("alice");
    }

    @Test
    @DisplayName("Should throw ConflictException when email already exists")
    void registerDuplicateEmail() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerSession(new RegisterRequest("alice@example.com", "StrongPass123", "Alice")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");

        verify(userRepository, never()).saveAndFlush(any());
        verify(profileService, never()).createInitialProfile(any(), any());
    }

    @Test
    @DisplayName("Should map DataIntegrityViolationException on concurrent duplicate email to ConflictException")
    void registerConcurrentDuplicateEmail() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> authService.registerSession(new RegisterRequest("alice@example.com", "StrongPass123", "Alice")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");

        verify(profileService, never()).createInitialProfile(any(), any());
    }

    @Test
    @DisplayName("Should authenticate valid credentials and return access and refresh tokens")
    void loginSuccess() {
        UUID userId = UUID.randomUUID();
        User user = new User("alice@example.com", passwordEncoder.encode("StrongPass123"));
        ReflectionTestUtils.setField(user, "id", userId);

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(profileService.getIdentitySummary(userId))
                .thenReturn(new com.rally.profile.service.ProfileService.IdentityProfileSummary("Alice", "alice"));
        when(refreshTokenService.issueRefreshToken(userId)).thenReturn("login-refresh-token");

        AuthService.IssuedAuthSession issued = authService.loginSession(new LoginRequest("ALICE@example.com", "StrongPass123"));

        assertThat(jwtService.validateToken(issued.accessToken())).isTrue();
        assertThat(jwtService.extractUserId(issued.accessToken())).isEqualTo(userId);
        assertThat(issued.refreshToken()).isEqualTo("login-refresh-token");
        assertThat(issued.response().user().displayName()).isEqualTo("Alice");
        assertThat(issued.response().user().username()).isEqualTo("alice");
    }

    @Test
    @DisplayName("Should rotate refresh token and issue new access token")
    void refreshSuccess() {
        UUID userId = UUID.randomUUID();
        User user = new User("alice@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", userId);

        when(refreshTokenService.rotateRefreshToken("old-refresh"))
                .thenReturn(new RefreshTokenService.RotatedToken(userId, "new-refresh"));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(profileService.getIdentitySummary(userId))
                .thenReturn(new com.rally.profile.service.ProfileService.IdentityProfileSummary("Alice", "alice"));

        AuthService.IssuedAuthSession issued = authService.refreshSession("old-refresh");

        assertThat(jwtService.validateToken(issued.accessToken())).isTrue();
        assertThat(issued.refreshToken()).isEqualTo("new-refresh");
    }

    @Test
    @DisplayName("Should delegate logout revocation to RefreshTokenService")
    void logoutDelegatesToRefreshTokenService() {
        UUID userId = UUID.randomUUID();
        authService.logout(userId, "my-refresh-token");

        verify(refreshTokenService).revokeOnLogout(userId, "my-refresh-token");
    }

    @Test
    @DisplayName("Should reject wrong password with BadCredentialsException")
    void loginWrongPassword() {
        User user = new User("alice@example.com", passwordEncoder.encode("StrongPass123"));
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.loginSession(new LoginRequest("alice@example.com", "WrongPass123")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Should reject disabled user or passwordless OAuth user on login")
    void loginDisabledUser() {
        User user = new User("alice@example.com", passwordEncoder.encode("StrongPass123"));
        user.setActive(false);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.loginSession(new LoginRequest("alice@example.com", "StrongPass123")))
                .isInstanceOf(DisabledException.class);

        User oauthOnly = User.createOAuthUser("oauth@example.com");
        when(userRepository.findByEmail("oauth@example.com")).thenReturn(Optional.of(oauthOnly));

        assertThatThrownBy(() -> authService.loginSession(new LoginRequest("oauth@example.com", "AnyPass123")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Should return current user identity")
    void getCurrentIdentity() {
        UUID userId = UUID.randomUUID();
        User user = new User("alice@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", userId);
        Instant createdAt = Instant.now();
        ReflectionTestUtils.setField(user, "createdAt", createdAt);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(profileService.getIdentitySummary(eq(userId)))
                .thenReturn(new com.rally.profile.service.ProfileService.IdentityProfileSummary("Alice", "alice"));

        UserIdentityResponse identity = authService.getCurrentIdentity(userId);

        assertThat(identity.id()).isEqualTo(userId);
        assertThat(identity.email()).isEqualTo("alice@example.com");
        assertThat(identity.displayName()).isEqualTo("Alice");
        assertThat(identity.username()).isEqualTo("alice");
        assertThat(identity.createdAt()).isEqualTo(createdAt);
    }
}
