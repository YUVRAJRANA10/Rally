package com.rally.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.shared.exception.ErrorResponse;
import com.rally.shared.security.AuthRateLimitFilter;
import com.rally.shared.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.util.StringUtils;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AuthRateLimitFilter authRateLimitFilter;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider;
    private final CookieOAuth2AuthorizationRequestRepository cookieAuthorizationRequestRepository;
    private final AuthenticationSuccessHandler oauth2SuccessHandler;
    private final AuthenticationFailureHandler oauth2FailureHandler;
    private final boolean cookieSecure;
    private final String cookieSameSite;
    private final String cookieDomain;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            AuthRateLimitFilter authRateLimitFilter,
            ObjectMapper objectMapper,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider,
            CookieOAuth2AuthorizationRequestRepository cookieAuthorizationRequestRepository,
            @Qualifier("oauth2AuthenticationSuccessHandler") AuthenticationSuccessHandler oauth2SuccessHandler,
            @Qualifier("oauth2AuthenticationFailureHandler") AuthenticationFailureHandler oauth2FailureHandler,
            @Value("${rally.auth.cookie.secure:false}") boolean cookieSecure,
            @Value("${rally.auth.cookie.same-site:Lax}") String cookieSameSite,
            @Value("${rally.auth.cookie.domain:}") String cookieDomain) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authRateLimitFilter = authRateLimitFilter;
        this.objectMapper = objectMapper;
        this.clientRegistrationProvider = clientRegistrationProvider;
        this.cookieAuthorizationRequestRepository = cookieAuthorizationRequestRepository;
        this.oauth2SuccessHandler = oauth2SuccessHandler;
        this.oauth2FailureHandler = oauth2FailureHandler;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = StringUtils.hasText(cookieSameSite) ? cookieSameSite.trim() : "Lax";
        this.cookieDomain = StringUtils.hasText(cookieDomain) ? cookieDomain.trim() : "";
        if ("None".equalsIgnoreCase(this.cookieSameSite) && !this.cookieSecure) {
            throw new IllegalStateException("rally.auth.cookie.secure must be true when same-site is None");
        }
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookiePath("/");
        csrfTokenRepository.setCookieCustomizer(cookie -> {
            cookie.secure(cookieSecure);
            cookie.sameSite(cookieSameSite);
            if (StringUtils.hasText(cookieDomain)) {
                cookie.domain(cookieDomain);
            }
        });

        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        // Eagerly resolve CSRF tokens so XSRF-TOKEN is populated cleanly on initial GET requests.
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        AuthenticationEntryPoint apiUnauthorizedEntryPoint = (request, response, authException) -> {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ErrorResponse error = new ErrorResponse(
                    HttpStatus.UNAUTHORIZED.value(),
                    "UNAUTHORIZED",
                    "Authentication is required to access this resource",
                    request.getRequestURI()
            );
            objectMapper.writeValue(response.getOutputStream(), error);
        };

        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository)
                .csrfTokenRequestHandler(csrfRequestHandler)
            )
            .cors(cors -> {})
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(apiUnauthorizedEntryPoint)
                .defaultAuthenticationEntryPointFor(
                        apiUnauthorizedEntryPoint,
                        new AntPathRequestMatcher("/api/**")
                )
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    ErrorResponse error = new ErrorResponse(
                            HttpStatus.FORBIDDEN.value(),
                            "FORBIDDEN",
                            "Access is denied or CSRF validation failed",
                            request.getRequestURI()
                    );
                    objectMapper.writeValue(response.getOutputStream(), error);
                })
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                .requestMatchers(HttpMethod.GET,
                        "/api/v1/auth/csrf",
                        "/api/v1/auth/session").permitAll()
                .requestMatchers(HttpMethod.POST,
                        "/api/v1/auth/register",
                        "/api/v1/auth/login",
                        "/api/v1/auth/refresh",
                        "/api/v1/auth/logout").permitAll()
                .requestMatchers("/api/v1/users/me/**").authenticated()
                .requestMatchers(HttpMethod.GET,
                        "/api/v1/users/*/profile",
                        "/api/v1/users/by-username/*/profile").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/skills").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/rallies", "/api/v1/rallies/*").permitAll()
                .requestMatchers("/ws/**").authenticated()
                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated()
            );

        if (clientRegistrationProvider.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                .authorizationEndpoint(ep -> ep.authorizationRequestRepository(cookieAuthorizationRequestRepository))
                .successHandler(oauth2SuccessHandler)
                .failureHandler(oauth2FailureHandler)
            );
        }

        http
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(authRateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
