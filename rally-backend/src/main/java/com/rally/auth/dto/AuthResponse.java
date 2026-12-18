package com.rally.auth.dto;

public record AuthResponse(
        long expiresIn,
        UserIdentityResponse user,
        boolean verificationRequired
) {
    public AuthResponse(long expiresIn, UserIdentityResponse user) {
        this(expiresIn, user, false);
    }
}
