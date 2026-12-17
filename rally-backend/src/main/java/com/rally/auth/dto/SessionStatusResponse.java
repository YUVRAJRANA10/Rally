package com.rally.auth.dto;

public record SessionStatusResponse(
        boolean authenticated,
        boolean canRefresh,
        UserIdentityResponse user,
        String csrfToken
) {
}
