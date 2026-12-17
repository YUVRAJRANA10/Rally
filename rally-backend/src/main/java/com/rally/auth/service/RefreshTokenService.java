package com.rally.auth.service;

import com.rally.auth.domain.RefreshToken;
import com.rally.auth.repository.RefreshTokenRepository;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtService jwtService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
    }

    @Transactional
    public String issueRefreshToken(UUID userId) {
        String rawToken = generateOpaqueToken();
        String tokenHash = hashToken(rawToken);
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(jwtService.getRefreshTokenExpirationMs());

        refreshTokenRepository.save(new RefreshToken(userId, tokenHash, now, expiresAt));
        return rawToken;
    }

    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public RotatedToken rotateRefreshToken(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);
        Instant now = Instant.now();

        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (existing.isRevoked()) {
            int revokedCount = refreshTokenRepository.revokeAllActiveByUserId(existing.getUserId(), now);
            log.warn("Refresh token reuse detected for userId={}; revoked {} active token(s)",
                    existing.getUserId(), revokedCount);
            throw new RefreshTokenReuseException("Refresh token reuse detected; please sign in again");
        }

        if (existing.isExpiredAt(now)) {
            throw new BadCredentialsException("Refresh token has expired");
        }

        existing.revoke(now);
        refreshTokenRepository.save(existing);

        String nextRawToken = issueRefreshToken(existing.getUserId());
        return new RotatedToken(existing.getUserId(), nextRawToken);
    }

    @Transactional
    public void revokeOnLogout(UUID currentUserId, String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (!existing.getUserId().equals(currentUserId)) {
            throw new ForbiddenException("Refresh token does not belong to current user");
        }

        if (!existing.isRevoked()) {
            existing.revoke(Instant.now());
            refreshTokenRepository.save(existing);
        }
    }

    @Transactional
    public void revokeByRawTokenIfPresent(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = hashToken(rawRefreshToken);
        refreshTokenRepository.findByTokenHashForUpdate(tokenHash).ifPresent(existing -> {
            if (!existing.isRevoked()) {
                existing.revoke(Instant.now());
                refreshTokenRepository.save(existing);
            }
        });
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        refreshTokenRepository.revokeAllActiveByUserId(userId, Instant.now());
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public record RotatedToken(UUID userId, String refreshToken) {
    }
}
