package com.rally.auth.dto;

public record AuthResponse(
        long expiresIn,
        UserIdentityResponse user
) {
}
