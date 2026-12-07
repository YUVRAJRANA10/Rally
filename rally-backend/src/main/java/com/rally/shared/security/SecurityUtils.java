package com.rally.shared.security;

import com.rally.shared.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<UUID> getOptionalCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return Optional.empty();
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof UUID uuid) {
            return Optional.of(uuid);
        }

        if (principal instanceof String str) {
            try {
                return Optional.of(UUID.fromString(str));
            } catch (IllegalArgumentException e) {
                throw new ForbiddenException("Invalid user ID in principal: " + str);
            }
        }

        throw new ForbiddenException("Unexpected principal type: " + principal.getClass().getName());
    }

    public static UUID getCurrentUserId() {
        return getOptionalCurrentUserId()
                .orElseThrow(() -> new ForbiddenException("No authenticated user in context"));
    }
}
