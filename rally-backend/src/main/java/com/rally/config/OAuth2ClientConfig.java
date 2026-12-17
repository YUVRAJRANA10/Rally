package com.rally.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.service.AuthCookieService;
import com.rally.auth.service.AuthService;
import com.rally.auth.service.OAuth2AuthService;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Configuration
public class OAuth2ClientConfig {

    private static final Logger log = LoggerFactory.getLogger(OAuth2ClientConfig.class);

    private final String googleClientId;
    private final String googleClientSecret;
    private final String frontendBaseUrl;

    public OAuth2ClientConfig(
            @Value("${rally.auth.oauth2.google.client-id:}") String googleClientId,
            @Value("${rally.auth.oauth2.google.client-secret:}") String googleClientSecret,
            @Value("${rally.auth.oauth2.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
        this.googleClientId = googleClientId != null ? googleClientId.trim() : "";
        this.googleClientSecret = googleClientSecret != null ? googleClientSecret.trim() : "";
        this.frontendBaseUrl = validateFrontendBaseUrl(frontendBaseUrl);
    }

    public List<String> getEnabledProviders() {
        return isGoogleEnabled() ? List.of("google") : List.of();
    }

    public boolean isGoogleEnabled() {
        return StringUtils.hasText(googleClientId) && StringUtils.hasText(googleClientSecret);
    }

    @Bean
    public CookieOAuth2AuthorizationRequestRepository cookieOAuth2AuthorizationRequestRepository(
            ObjectMapper objectMapper,
            @Value("${jwt.secret}") String jwtSecret,
            @Value("${rally.auth.cookie.secure:false}") boolean cookieSecure) {
        return new CookieOAuth2AuthorizationRequestRepository(objectMapper, jwtSecret, cookieSecure);
    }

    @Bean
    @Conditional(GoogleConfiguredCondition.class)
    public ClientRegistrationRepository clientRegistrationRepository() {
        ClientRegistration googleRegistration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(googleClientId)
                .clientSecret(googleClientSecret)
                .scope("openid", "profile", "email")
                .build();
        return new InMemoryClientRegistrationRepository(googleRegistration);
    }

    @Bean
    public AuthenticationSuccessHandler oauth2AuthenticationSuccessHandler(
            OAuth2AuthService oauth2AuthService,
            AuthCookieService authCookieService,
            CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        return (request, response, authentication) -> {
            authorizationRequestRepository.clearCookie(response);

            if (!(authentication instanceof OAuth2AuthenticationToken oauthToken)) {
                redirectError(response, "provider_error");
                return;
            }

            OAuth2User principal = oauthToken.getPrincipal();
            Map<String, Object> attrs = principal.getAttributes();
            String sub = asString(attrs.get("sub"));
            String email = asString(attrs.get("email"));
            boolean emailVerified = isEmailVerified(attrs.get("email_verified"));
            String name = asString(attrs.get("name"));
            String picture = asString(attrs.get("picture"));

            try {
                AuthService.IssuedAuthSession issued = oauth2AuthService.authenticateGoogleUser(
                        sub,
                        email,
                        emailVerified,
                        name,
                        picture
                );
                authCookieService.addAuthCookies(response, issued.accessToken(), issued.refreshToken());
                response.sendRedirect(frontendBaseUrl + "/oauth/callback");
            } catch (DisabledException ex) {
                log.warn("OAuth sign-in blocked for disabled account");
                redirectError(response, "account_disabled");
            } catch (BadCredentialsException ex) {
                log.warn("OAuth sign-in rejected: {}", ex.getMessage());
                redirectError(response, "unverified_email");
            } catch (Exception ex) {
                log.warn("OAuth sign-in failed unexpectedly: {}", ex.getMessage());
                redirectError(response, "oauth_failed");
            }
        };
    }

    @Bean
    public AuthenticationFailureHandler oauth2AuthenticationFailureHandler(
            CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        return (request, response, exception) -> {
            authorizationRequestRepository.clearCookie(response);
            String errorCode = "oauth_failed";
            if (exception instanceof OAuth2AuthenticationException oauthEx) {
                String providerCode = oauthEx.getError().getErrorCode();
                if ("access_denied".equalsIgnoreCase(providerCode)) {
                    errorCode = "cancelled";
                }
            }
            log.warn("OAuth authentication failure: {}", exception.getMessage());
            redirectError(response, errorCode);
        };
    }

    private void redirectError(HttpServletResponse response, String errorCode) throws java.io.IOException {
        String encoded = URLEncoder.encode(errorCode, StandardCharsets.UTF_8);
        response.sendRedirect(frontendBaseUrl + "/signin?oauth_error=" + encoded);
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private boolean isEmailVerified(Object value) {
        if (value instanceof Boolean boolVal) {
            return boolVal;
        }
        if (value instanceof String strVal) {
            return "true".equalsIgnoreCase(strVal.trim());
        }
        return false;
    }

    private static String validateFrontendBaseUrl(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            throw new IllegalStateException("rally.auth.oauth2.frontend-base-url must not be blank");
        }
        String cleaned = rawUrl.trim().replaceAll("/+$", "");
        URI parsed = URI.create(cleaned);
        String scheme = parsed.getScheme();
        if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) || !StringUtils.hasText(parsed.getHost())) {
            throw new IllegalStateException("rally.auth.oauth2.frontend-base-url must be a valid HTTP(S) URL");
        }
        return cleaned;
    }

    static class GoogleConfiguredCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String clientId = context.getEnvironment().getProperty("rally.auth.oauth2.google.client-id", "");
            String clientSecret = context.getEnvironment().getProperty("rally.auth.oauth2.google.client-secret", "");
            return StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret);
        }
    }
}
