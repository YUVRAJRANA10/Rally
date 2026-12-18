package com.rally.auth.service;

import com.rally.auth.domain.AuthActionToken;
import com.rally.auth.domain.AuthActionTokenType;
import com.rally.auth.repository.AuthActionTokenRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AuthActionTokenService {

    private static final Duration CODE_TTL = Duration.ofMinutes(15);
    private static final int MAX_ATTEMPTS = 5;

    private final AuthActionTokenRepository tokenRepository;
    private final EmailSender emailSender;
    private final MailConfigProperties mailConfig;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthActionTokenService(
            AuthActionTokenRepository tokenRepository,
            EmailSender emailSender,
            MailConfigProperties mailConfig) {
        this.tokenRepository = tokenRepository;
        this.emailSender = emailSender;
        this.mailConfig = mailConfig;
    }

    @Transactional
    public void sendEmailVerificationCode(UUID userId, String email, String displayName) {
        String code = issueOtp(userId, AuthActionTokenType.EMAIL_VERIFICATION);
        String link = mailConfig.getAppBaseUrl()
                + "/verify-email?email=" + encodeParam(email)
                + "&code=" + encodeParam(code);

        String greeting = StringUtils.hasText(displayName) ? displayName.trim() : "Builder";
        String subject = "Verify your Rally email (" + code + ")";
        String textBody = "Hi " + greeting + ",\n\n"
                + "Your Rally verification code is: " + code + "\n"
                + "This code expires in 15 minutes.\n\n"
                + "Or verify directly: " + link + "\n";
        String htmlBody = "<div style=\"font-family:sans-serif;max-width:520px;line-height:1.5;color:#1b1d1b\">"
                + "<h2 style=\"margin-bottom:8px\">Verify your Rally email</h2>"
                + "<p>Hi " + escapeHtml(greeting) + ",</p>"
                + "<p>Enter this 6-digit code in Rally to confirm your email address:</p>"
                + "<div style=\"font-size:28px;font-weight:700;letter-spacing:6px;padding:14px 18px;"
                + "background:#f2eee6;border-radius:10px;display:inline-block;margin:8px 0\">"
                + escapeHtml(code) + "</div>"
                + "<p style=\"color:#555\">This code expires in 15 minutes.</p>"
                + "<p><a href=\"" + escapeHtml(link) + "\" style=\"color:#0f4c3a;font-weight:600\">"
                + "Or click here to verify your email</a></p></div>";

        emailSender.sendEmail(email, subject, textBody, htmlBody);
    }

    @Transactional
    public void sendPasswordResetCode(UUID userId, String email, String displayName) {
        String code = issueOtp(userId, AuthActionTokenType.PASSWORD_RESET);
        String link = mailConfig.getAppBaseUrl()
                + "/reset-password?email=" + encodeParam(email)
                + "&code=" + encodeParam(code);

        String greeting = StringUtils.hasText(displayName) ? displayName.trim() : "Builder";
        String subject = "Reset your Rally password (" + code + ")";
        String textBody = "Hi " + greeting + ",\n\n"
                + "Your Rally password reset code is: " + code + "\n"
                + "This code expires in 15 minutes.\n\n"
                + "Reset link: " + link + "\n"
                + "If you did not request a password reset, you can ignore this email.\n";
        String htmlBody = "<div style=\"font-family:sans-serif;max-width:520px;line-height:1.5;color:#1b1d1b\">"
                + "<h2 style=\"margin-bottom:8px\">Reset your Rally password</h2>"
                + "<p>Hi " + escapeHtml(greeting) + ",</p>"
                + "<p>Use this 6-digit code to choose a new password:</p>"
                + "<div style=\"font-size:28px;font-weight:700;letter-spacing:6px;padding:14px 18px;"
                + "background:#f2eee6;border-radius:10px;display:inline-block;margin:8px 0\">"
                + escapeHtml(code) + "</div>"
                + "<p style=\"color:#555\">This code expires in 15 minutes.</p>"
                + "<p><a href=\"" + escapeHtml(link) + "\" style=\"color:#0f4c3a;font-weight:600\">"
                + "Continue to password reset</a></p>"
                + "<p style=\"font-size:13px;color:#666\">If you did not request this, you can safely ignore this message.</p></div>";

        emailSender.sendEmail(email, subject, textBody, htmlBody);
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public void verifyAndConsumeCode(UUID userId, AuthActionTokenType tokenType, String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            throw new BadCredentialsException("Verification code is required");
        }
        String normalizedCode = rawCode.trim();
        Instant now = Instant.now();

        List<AuthActionToken> pending = tokenRepository.findActiveForUpdate(userId, tokenType);
        if (pending.isEmpty()) {
            throw new BadCredentialsException("Invalid or expired verification code");
        }

        AuthActionToken token = pending.get(0);
        if (token.isExpiredAt(now)) {
            token.consume(now);
            tokenRepository.saveAndFlush(token);
            throw new BadCredentialsException("Verification code has expired. Please request a new one");
        }

        String candidateHash = hashOtp(tokenType, userId, normalizedCode);
        boolean matches = MessageDigest.isEqual(
                token.getTokenHash().getBytes(StandardCharsets.UTF_8),
                candidateHash.getBytes(StandardCharsets.UTF_8)
        );

        if (!matches) {
            token.incrementAttempts();
            if (token.getAttempts() >= MAX_ATTEMPTS) {
                token.consume(now);
            }
            tokenRepository.saveAndFlush(token);
            throw new BadCredentialsException("Invalid verification code");
        }

        tokenRepository.consumeAllPending(userId, tokenType, now);
    }

    private String issueOtp(UUID userId, AuthActionTokenType tokenType) {
        Instant now = Instant.now();
        tokenRepository.consumeAllPending(userId, tokenType, now);

        int value = secureRandom.nextInt(1_000_000);
        String code = String.format("%06d", value);
        String hash = hashOtp(tokenType, userId, code);
        tokenRepository.saveAndFlush(new AuthActionToken(userId, tokenType, hash, now.plus(CODE_TTL)));
        return code;
    }

    static String hashOtp(AuthActionTokenType type, UUID userId, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((type.name() + ":" + userId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String encodeParam(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String escapeHtml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
