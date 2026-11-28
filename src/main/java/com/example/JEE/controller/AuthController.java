package com.example.JEE.controller;

import com.example.JEE.dto.PasswordResetCompletionRequest;
import com.example.JEE.dto.PasswordResetRequest;
import com.example.JEE.services.AuthenticatedSession;
import com.example.JEE.services.PasswordResetService;
import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dto.UserSignInResponse;
import com.example.JEE.services.UserSingInService;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String ACCESS_COOKIE = "access_token";
    private static final String REFRESH_COOKIE = "refresh_token";
    private static final String ACCESS_COOKIE_PATH = "/";
    private static final String REFRESH_COOKIE_PATH = "/api/auth";

    private final UserSingInService userSignInService;
    private final PasswordResetService passwordResetService;
    private final boolean secureCookies;

    public AuthController(
            UserSingInService userSignInService,
            PasswordResetService passwordResetService,
            @Value("${app.auth.cookies.secure:true}") boolean secureCookies) {
        this.userSignInService = userSignInService;
        this.passwordResetService = passwordResetService;
        this.secureCookies = secureCookies;
    }

    @PostMapping("/sign-in")
    public ResponseEntity<UserSignInResponse> signIn(@RequestBody UserSignInRequest request) {
        return sessionResponse(userSignInService.signIn(request));
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<Map<String, String>> requestPasswordReset(
            @RequestBody PasswordResetRequest request) {
        passwordResetService.requestPasswordReset(request);
        return ResponseEntity.accepted()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message",
                        "If the workspace and email match an account, reset instructions will be sent."));
    }

    @PostMapping("/password-reset/complete")
    public ResponseEntity<Void> completePasswordReset(
            @RequestBody PasswordResetCompletionRequest request) {
        passwordResetService.completePasswordReset(request);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/refresh")
    public ResponseEntity<UserSignInResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return sessionResponse(userSignInService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        userSignInService.logout(refreshToken);
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, expiredCookie(ACCESS_COOKIE, ACCESS_COOKIE_PATH));
        headers.add(HttpHeaders.SET_COOKIE, expiredCookie(REFRESH_COOKIE, REFRESH_COOKIE_PATH));
        return ResponseEntity.noContent().headers(headers).build();
    }

    @GetMapping("/me")
    public UserSignInResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return new UserSignInResponse(
                java.util.UUID.fromString(jwt.getSubject()), roles.get(0));
    }

    @GetMapping("/csrf")
    public Map<String, String> csrfToken(CsrfToken csrfToken) {
        return Map.of(
                "headerName", csrfToken.getHeaderName(),
                "token", csrfToken.getToken());
    }

    private ResponseEntity<UserSignInResponse> sessionResponse(AuthenticatedSession session) {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(CacheControl.noStore());
        headers.add(HttpHeaders.PRAGMA, "no-cache");
        headers.add(HttpHeaders.SET_COOKIE, authCookie(
                ACCESS_COOKIE, session.accessToken(), ACCESS_COOKIE_PATH, session.accessTokenTtl()));
        headers.add(HttpHeaders.SET_COOKIE, authCookie(
                REFRESH_COOKIE, session.refreshToken(), REFRESH_COOKIE_PATH, session.refreshTokenTtl()));
        return ResponseEntity.ok().headers(headers).body(session.user());
    }

    private String authCookie(String name, String value, String path, java.time.Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build()
                .toString();
    }

    private String expiredCookie(String name, String path) {
        return ResponseCookie.from(name, "")
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Strict")
                .path(path)
                .maxAge(java.time.Duration.ZERO)
                .build()
                .toString();
    }
}
