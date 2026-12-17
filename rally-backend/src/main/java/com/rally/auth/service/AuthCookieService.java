package com.rally.auth.service;

import com.rally.shared.security.JwtService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Component
public class AuthCookieService {

    public static final String DEFAULT_ACCESS_COOKIE_NAME = "rally_access_token";
    public static final String DEFAULT_REFRESH_COOKIE_NAME = "rally_refresh_token";
    private static final String ACCESS_COOKIE_PATH = "/";
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    private final String accessCookieName;
    private final String refreshCookieName;
    private final boolean secure;
    private final String sameSite;
    private final String domain;
    private final JwtService jwtService;

    public AuthCookieService(
            @Value("${rally.auth.cookie.access-name:rally_access_token}") String accessCookieName,
            @Value("${rally.auth.cookie.refresh-name:rally_refresh_token}") String refreshCookieName,
            @Value("${rally.auth.cookie.secure:false}") boolean secure,
            @Value("${rally.auth.cookie.same-site:Lax}") String sameSite,
            @Value("${rally.auth.cookie.domain:}") String domain,
            JwtService jwtService) {
        this.accessCookieName = accessCookieName;
        this.refreshCookieName = refreshCookieName;
        this.secure = secure;
        this.sameSite = StringUtils.hasText(sameSite) ? sameSite.trim() : "Lax";
        this.domain = StringUtils.hasText(domain) ? domain.trim() : "";
        if ("None".equalsIgnoreCase(this.sameSite) && !this.secure) {
            throw new IllegalStateException("rally.auth.cookie.secure must be true when same-site is None");
        }
        this.jwtService = jwtService;
    }

    public String getAccessCookieName() {
        return accessCookieName;
    }

    public String getRefreshCookieName() {
        return refreshCookieName;
    }

    public void addAuthCookies(HttpServletResponse response, String accessToken, String refreshToken) {
        response.addHeader(HttpHeaders.SET_COOKIE, buildAccessCookie(accessToken, Duration.ofMillis(jwtService.getAccessTokenExpirationMs())).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, buildRefreshCookie(refreshToken, Duration.ofMillis(jwtService.getRefreshTokenExpirationMs())).toString());
    }

    public void clearAuthCookies(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, buildAccessCookie("", Duration.ZERO).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, buildRefreshCookie("", Duration.ZERO).toString());
    }

    public String extractCookieValue(HttpServletRequest request, String cookieName) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return cookie.getValue().trim();
            }
        }
        return null;
    }

    private ResponseCookie buildAccessCookie(String value, Duration maxAge) {
        return buildCookie(accessCookieName, value, ACCESS_COOKIE_PATH, maxAge);
    }

    private ResponseCookie buildRefreshCookie(String value, Duration maxAge) {
        return buildCookie(refreshCookieName, value, REFRESH_COOKIE_PATH, maxAge);
    }

    private ResponseCookie buildCookie(String name, String value, String path, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(path)
                .maxAge(maxAge);
        if (StringUtils.hasText(domain)) {
            builder.domain(domain);
        }
        return builder.build();
    }
}
