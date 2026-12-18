package com.rally.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Locale;

@Component
public class MailConfigProperties {

    private static final String DEFAULT_FROM = "Rally <onboarding@resend.dev>";

    private final String resendApiKey;
    private final String fromAddress;
    private final String appBaseUrl;
    private final EmailVerificationMode verificationMode;

    public MailConfigProperties(
            @Value("${rally.mail.resend-api-key:}") String resendApiKey,
            @Value("${rally.mail.from:}") String fromAddress,
            @Value("${rally.auth.oauth2.frontend-base-url:http://localhost:5173}") String appBaseUrl,
            @Value("${rally.auth.email-verification.mode:auto}") String rawMode) {
        this.resendApiKey = resendApiKey != null ? resendApiKey.trim() : "";
        this.fromAddress = StringUtils.hasText(fromAddress) ? fromAddress.trim() : DEFAULT_FROM;
        this.appBaseUrl = normalizeBaseUrl(appBaseUrl);
        this.verificationMode = parseMode(rawMode);
    }

    public boolean isConfigured() {
        return StringUtils.hasText(resendApiKey);
    }

    public boolean isVerificationRequired() {
        return switch (verificationMode) {
            case REQUIRED -> true;
            case DISABLED -> false;
            case AUTO -> isConfigured();
        };
    }

    public String getResendApiKey() {
        return resendApiKey;
    }

    public String getFromAddress() {
        return fromAddress;
    }

    public String getAppBaseUrl() {
        return appBaseUrl;
    }

    public EmailVerificationMode getVerificationMode() {
        return verificationMode;
    }

    private String normalizeBaseUrl(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "http://localhost:5173";
        }
        return raw.trim().replaceAll("/+$", "");
    }

    private EmailVerificationMode parseMode(String raw) {
        if (!StringUtils.hasText(raw)) {
            return EmailVerificationMode.AUTO;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "required", "true", "strict" -> EmailVerificationMode.REQUIRED;
            case "disabled", "false", "off" -> EmailVerificationMode.DISABLED;
            default -> EmailVerificationMode.AUTO;
        };
    }

    public enum EmailVerificationMode {
        AUTO,
        REQUIRED,
        DISABLED
    }
}
