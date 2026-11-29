package com.example.JEE.config;

import jakarta.servlet.http.Cookie;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {
    private static final String ACCESS_COOKIE = "access_token";

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            @Value("${app.auth.cookies.secure:true}") boolean secureCookies) throws Exception {
        CookieCsrfTokenRepository csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokens.setCookieCustomizer(cookie -> cookie
                .path("/")
                .secure(secureCookies)
                .sameSite("Strict"));

        http.csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokens)
                        .ignoringRequestMatchers(
                                "/api/auth/sign-in",
                                "/api/auth/refresh",
                                "/api/auth/logout",
                                "/api/tenants/register",
                                "/api/stripe/webhook"))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/assets/**",
                                "/favicon.ico",
                                "/payment/success",
                                "/payment/cancelled",
                                "/payment-success.html",
                                "/payment-cancelled.html",
                                "/error",
                                "/api/auth/sign-in",
                                "/api/auth/refresh",
                                "/api/auth/logout",
                                "/api/auth/csrf",
                                "/api/tenants/register",
                                "/api/stripe/webhook")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/audit-logs")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/auth/me")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/password-reset/request",
                                "/api/auth/password-reset/complete")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/invoices")
                        .hasAnyRole("TENANT_ADMIN", "TENANT_MANAGER", "TENANT_ACCOUNTANT")
                        .requestMatchers(HttpMethod.POST, "/api/users")
                        .hasRole("TENANT_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/plans", "/api/plans/*/prices")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.PUT, "/api/plans/*")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/plans/*/deactivate")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/customers")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.PUT, "/api/customers/*")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/customers/*/archive")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/subscriptions", "/api/subscriptions/*/cancel")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/subscriptions/*/price",
                                "/api/subscriptions/*/cancel-at-period-end")
                        .hasRole("TENANT_MANAGER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/stripe/connect/onboarding",
                                "/api/stripe/connect/synchronize")
                        .hasRole("TENANT_ADMIN")
                        .requestMatchers("/api/**")
                        .hasAnyRole("TENANT_ADMIN", "TENANT_MANAGER")
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(accessTokenCookieResolver())
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    private BearerTokenResolver accessTokenCookieResolver() {
        return request -> {
            String path = request.getRequestURI();
            if (path.startsWith("/assets/")
                    || path.equals("/api/auth/sign-in")
                    || path.equals("/api/auth/refresh")
                    || path.equals("/api/auth/logout")
                    || path.equals("/api/auth/csrf")
                    || path.equals("/api/auth/password-reset/request")
                    || path.equals("/api/auth/password-reset/complete")
                    || path.equals("/api/tenants/register")) {
                return null;
            }
            Cookie[] cookies = request.getCookies();
            if (cookies == null) {
                return null;
            }
            return Arrays.stream(cookies)
                    .filter(cookie -> ACCESS_COOKIE.equals(cookie.getName()))
                    .map(Cookie::getValue)
                    .findFirst()
                    .orElse(null);
        };
    }

    private Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
        return jwt -> {
            if (!"access".equals(jwt.getClaimAsString("token_use"))) {
                throw new JwtException("Access token required");
            }
            List<String> roles = jwt.getClaimAsStringList("roles");
            if (jwt.getSubject() == null
                    || jwt.getClaimAsString("user_id") == null
                    || jwt.getClaimAsString("tenant_id") == null
                    || roles == null
                    || roles.isEmpty()) {
                throw new JwtException("Access token is missing required identity claims");
            }
            return new JwtAuthenticationToken(
                    jwt,
                    roles.stream()
                            .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                            .toList());
        };
    }
}
