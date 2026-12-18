package com.rally.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.shared.exception.ErrorResponse;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final int LOGIN_LIMIT_PER_MINUTE = 10;
    private static final int REGISTER_LIMIT_PER_MINUTE = 5;
    private static final int REFRESH_LIMIT_PER_MINUTE = 20;
    private static final int VERIFY_CODE_LIMIT_PER_MINUTE = 10;
    private static final int EMAIL_ACTION_LIMIT_PER_MINUTE = 5;

    private final boolean enabled;
    private final String refreshCookieName;
    private final ObjectMapper objectMapper;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(
            @Value("${rally.rate-limit.enabled:true}") boolean enabled,
            @Value("${rally.auth.cookie.refresh-name:rally_refresh_token}") String refreshCookieName,
            ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.refreshCookieName = refreshCookieName;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        if (!enabled || !HttpMethod.POST.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        if ("/api/v1/auth/refresh".equals(path) && !hasNonBlankCookie(request, refreshCookieName)) {
            filterChain.doFilter(request, response);
            return;
        }

        int limit = resolveLimit(path);
        if (limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String bucketKey = request.getRequestURI() + ":" + request.getRemoteAddr();
        Bucket bucket = buckets.computeIfAbsent(bucketKey, k -> createBucket(limit));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
            return;
        }

        long waitSeconds = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1L);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(waitSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ErrorResponse error = new ErrorResponse(
                HttpStatus.TOO_MANY_REQUESTS.value(),
                "TOO_MANY_REQUESTS",
                "Too many requests. Please try again later.",
                request.getRequestURI()
        );
        objectMapper.writeValue(response.getOutputStream(), error);
    }

    private int resolveLimit(String path) {
        if ("/api/v1/auth/login".equals(path)) {
            return LOGIN_LIMIT_PER_MINUTE;
        }
        if ("/api/v1/auth/register".equals(path)) {
            return REGISTER_LIMIT_PER_MINUTE;
        }
        if ("/api/v1/auth/refresh".equals(path)) {
            return REFRESH_LIMIT_PER_MINUTE;
        }
        if ("/api/v1/auth/verify-email".equals(path)) {
            return VERIFY_CODE_LIMIT_PER_MINUTE;
        }
        if ("/api/v1/auth/resend-verification".equals(path)
                || "/api/v1/auth/forgot-password".equals(path)
                || "/api/v1/auth/reset-password".equals(path)) {
            return EMAIL_ACTION_LIMIT_PER_MINUTE;
        }
        return -1;
    }

    private boolean hasNonBlankCookie(HttpServletRequest request, String cookieName) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return true;
            }
        }
        return false;
    }

    private Bucket createBucket(int capacityPerMinute) {
        Bandwidth bandwidth = Bandwidth.builder()
                .capacity(capacityPerMinute)
                .refillGreedy(capacityPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder()
                .addLimit(bandwidth)
                .build();
    }
}
