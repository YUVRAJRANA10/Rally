package com.rally.auth;

import com.rally.auth.domain.RefreshToken;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.auth.service.RefreshTokenReuseException;
import com.rally.auth.service.RefreshTokenService;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;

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
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private JwtService jwtService;
    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(
                "cmFsbHktdGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5ISE=",
                900_000L,
                2_592_000_000L
        );
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, jwtService);
    }

    @Test
    @DisplayName("Should store SHA-256 hash instead of raw refresh token")
    void issueRefreshTokenStoresHash() {
        UUID userId = UUID.randomUUID();

        String rawToken = refreshTokenService.issueRefreshToken(userId);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken saved = captor.getValue();

        assertThat(rawToken).isNotBlank();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getTokenHash()).hasSize(64);
        assertThat(saved.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(saved.isRevoked()).isFalse();
    }

    @Test
    @DisplayName("Should revoke old token and issue new token on rotation")
    void rotateRefreshTokenSuccess() {
        UUID userId = UUID.randomUUID();
        RefreshToken existing = new RefreshToken(
                userId,
                "existing-hash",
                Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(3600)
        );
        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(existing));

        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotateRefreshToken("raw-token");

        assertThat(existing.isRevoked()).isTrue();
        assertThat(existing.getRevokedAt()).isNotNull();
        assertThat(rotated.userId()).isEqualTo(userId);
        assertThat(rotated.refreshToken()).isNotBlank();
    }

    @Test
    @DisplayName("Should revoke all active tokens and throw RefreshTokenReuseException on revoked token replay")
    void rotateRevokedTokenTriggersReuseDetection() {
        UUID userId = UUID.randomUUID();
        RefreshToken revoked = new RefreshToken(
                userId,
                "revoked-hash",
                Instant.now().minusSeconds(120),
                Instant.now().plusSeconds(3600)
        );
        revoked.revoke(Instant.now().minusSeconds(30));

        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(revoked));
        when(refreshTokenRepository.revokeAllActiveByUserId(eq(userId), any(Instant.class))).thenReturn(2);

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken("replayed-token"))
                .isInstanceOf(RefreshTokenReuseException.class);

        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(userId), any(Instant.class));
    }

    @Test
    @DisplayName("Should reject expired refresh token")
    void rotateExpiredTokenThrowsBadCredentials() {
        RefreshToken expired = new RefreshToken(
                UUID.randomUUID(),
                "expired-hash",
                Instant.now().minusSeconds(3600),
                Instant.now().minusSeconds(10)
        );
        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken("expired-token"))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Should reject logout when refresh token belongs to a different user")
    void logoutWrongOwnerThrowsForbidden() {
        UUID ownerId = UUID.randomUUID();
        UUID callerId = UUID.randomUUID();
        RefreshToken existing = new RefreshToken(
                ownerId,
                "token-hash",
                Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(3600)
        );
        when(refreshTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> refreshTokenService.revokeOnLogout(callerId, "raw-token"))
                .isInstanceOf(ForbiddenException.class);
    }
}
