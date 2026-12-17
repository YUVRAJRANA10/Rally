package com.rally.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.config.CookieOAuth2AuthorizationRequestRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CookieOAuth2AuthorizationRequestRepositoryTest {

    private final CookieOAuth2AuthorizationRequestRepository repository =
            new CookieOAuth2AuthorizationRequestRepository(
                    new ObjectMapper(),
                    "cmFsbHktdGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5ISE=",
                    false
            );

    @Test
    @DisplayName("Should serialize, sign, restore, reject tampered cookies, and clear OAuth request cookie")
    void roundTripAndTamperRejection() {
        OAuth2AuthorizationRequest original = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("client-123")
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .scopes(Set.of("openid", "profile", "email"))
                .state("state-xyz")
                .additionalParameters(Map.of("code_challenge", "challenge-1"))
                .attributes(Map.of("registration_id", "google", "code_verifier", "verifier-1"))
                .build();

        MockHttpServletResponse saveResponse = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(original, new MockHttpServletRequest(), saveResponse);

        Cookie savedCookie = saveResponse.getCookie(
                CookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE_NAME);
        assertThat(savedCookie).isNotNull();
        assertThat(savedCookie.isHttpOnly()).isTrue();

        MockHttpServletRequest loadRequest = new MockHttpServletRequest();
        loadRequest.setCookies(savedCookie);

        OAuth2AuthorizationRequest restored = repository.loadAuthorizationRequest(loadRequest);
        assertThat(restored).isNotNull();
        assertThat(restored.getState()).isEqualTo("state-xyz");
        assertThat(restored.getClientId()).isEqualTo("client-123");
        assertThat(restored.getScopes()).containsExactlyInAnyOrder("openid", "profile", "email");
        assertThat(restored.<String>getAttribute("code_verifier")).isEqualTo("verifier-1");

        // Tampered signature must return null
        Cookie tampered = new Cookie(savedCookie.getName(), savedCookie.getValue() + "tamper");
        MockHttpServletRequest tamperedReq = new MockHttpServletRequest();
        tamperedReq.setCookies(tampered);
        assertThat(repository.loadAuthorizationRequest(tamperedReq)).isNull();

        // Removing clears cookie cleanly
        MockHttpServletResponse removeResponse = new MockHttpServletResponse();
        OAuth2AuthorizationRequest removed = repository.removeAuthorizationRequest(loadRequest, removeResponse);
        assertThat(removed).isNotNull();
        Cookie cleared = removeResponse.getCookie(
                CookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE_NAME);
        assertThat(cleared).isNotNull();
        assertThat(cleared.getMaxAge()).isZero();
    }
}
