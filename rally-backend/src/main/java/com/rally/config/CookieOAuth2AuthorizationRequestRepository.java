package com.rally.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Stateless, HMAC-SHA256 signed HttpOnly cookie store for short-lived OAuth 2.0 authorization requests.
 * Uses strict JSON serialization (no Java ObjectInputStream deserialization) so stateless backends
 * never need HttpSession / JSESSIONID during OAuth redirects.
 */
public class CookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    public static final String OAUTH2_AUTH_REQUEST_COOKIE_NAME = "rally_oauth2_auth_request";
    private static final long COOKIE_TTL_SECONDS = 180;

    private final ObjectMapper objectMapper;
    private final byte[] signingKeyBytes;
    private final boolean cookieSecure;

    public CookieOAuth2AuthorizationRequestRepository(
            ObjectMapper objectMapper,
            @Value("${jwt.secret}") String jwtSecret,
            @Value("${rally.auth.cookie.secure:false}") boolean cookieSecure) {
        this.objectMapper = objectMapper;
        this.cookieSecure = cookieSecure;
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            this.signingKeyBytes = sha256.digest(
                    ("rally-oauth2-cookie:" + jwtSecret).getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to initialize OAuth cookie signing key", ex);
        }
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        String rawCookie = extractCookie(request);
        if (!StringUtils.hasText(rawCookie)) {
            return null;
        }
        return verifyAndDeserialize(rawCookie);
    }

    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (authorizationRequest == null) {
            clearCookie(response);
            return;
        }

        try {
            StoredAuthRequest payload = new StoredAuthRequest(
                    authorizationRequest.getAuthorizationUri(),
                    authorizationRequest.getClientId(),
                    authorizationRequest.getRedirectUri(),
                    new LinkedHashSet<>(authorizationRequest.getScopes()),
                    authorizationRequest.getState(),
                    toStringMap(authorizationRequest.getAdditionalParameters()),
                    toStringMap(authorizationRequest.getAttributes()),
                    authorizationRequest.getAuthorizationRequestUri(),
                    Instant.now().plusSeconds(COOKIE_TTL_SECONDS).getEpochSecond()
            );

            byte[] jsonBytes = objectMapper.writeValueAsBytes(payload);
            String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(jsonBytes);
            String encodedSig = Base64.getUrlEncoder().withoutPadding().encodeToString(sign(encodedPayload));
            String cookieValue = encodedPayload + "." + encodedSig;

            ResponseCookie cookie = ResponseCookie.from(OAUTH2_AUTH_REQUEST_COOKIE_NAME, cookieValue)
                    .httpOnly(true)
                    .secure(cookieSecure)
                    .sameSite("Lax")
                    .path("/")
                    .maxAge(COOKIE_TTL_SECONDS)
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize OAuth2 authorization request", ex);
        }
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request,
            HttpServletResponse response) {
        OAuth2AuthorizationRequest existing = loadAuthorizationRequest(request);
        clearCookie(response);
        return existing;
    }

    public void clearCookie(HttpServletResponse response) {
        ResponseCookie expired = ResponseCookie.from(OAUTH2_AUTH_REQUEST_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, expired.toString());
    }

    private OAuth2AuthorizationRequest verifyAndDeserialize(String cookieValue) {
        try {
            int dot = cookieValue.indexOf('.');
            if (dot <= 0 || dot >= cookieValue.length() - 1) {
                return null;
            }
            String encodedPayload = cookieValue.substring(0, dot);
            String encodedSig = cookieValue.substring(dot + 1);

            byte[] expectedSig = sign(encodedPayload);
            byte[] actualSig = Base64.getUrlDecoder().decode(encodedSig);
            if (!MessageDigest.isEqual(expectedSig, actualSig)) {
                return null;
            }

            byte[] jsonBytes = Base64.getUrlDecoder().decode(encodedPayload);
            StoredAuthRequest stored = objectMapper.readValue(jsonBytes, StoredAuthRequest.class);
            if (stored.expiresAtEpochSeconds() < Instant.now().getEpochSecond()) {
                return null;
            }

            Map<String, Object> additionalParams = new LinkedHashMap<>();
            if (stored.additionalParameters() != null) {
                additionalParams.putAll(stored.additionalParameters());
            }
            Map<String, Object> attributes = new LinkedHashMap<>();
            if (stored.attributes() != null) {
                attributes.putAll(stored.attributes());
            }

            return OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri(stored.authorizationUri())
                    .clientId(stored.clientId())
                    .redirectUri(stored.redirectUri())
                    .scopes(stored.scopes() != null ? stored.scopes() : Set.of())
                    .state(stored.state())
                    .additionalParameters(additionalParams)
                    .attributes(attributes)
                    .authorizationRequestUri(stored.authorizationRequestUri())
                    .build();
        } catch (Exception ex) {
            return null;
        }
    }

    private byte[] sign(String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(signingKeyBytes, "HmacSHA256"));
        return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, String> toStringMap(Map<String, Object> source) {
        Map<String, String> result = new LinkedHashMap<>();
        if (source == null) {
            return result;
        }
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() instanceof String value) {
                result.put(entry.getKey(), value);
            }
        }
        return result;
    }

    private String extractCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (OAUTH2_AUTH_REQUEST_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private record StoredAuthRequest(
            String authorizationUri,
            String clientId,
            String redirectUri,
            Set<String> scopes,
            String state,
            Map<String, String> additionalParameters,
            Map<String, String> attributes,
            String authorizationRequestUri,
            long expiresAtEpochSeconds
    ) {
    }
}
