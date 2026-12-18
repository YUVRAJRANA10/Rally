package com.rally.auth.dto;

import java.util.List;

public record SessionStatusResponse(
        boolean authenticated,
        boolean canRefresh,
        UserIdentityResponse user,
        String csrfToken,
        List<String> oauthProviders,
        boolean emailDeliveryConfigured,
        boolean emailVerificationRequired,
        boolean mediaUploadConfigured
) {
}
