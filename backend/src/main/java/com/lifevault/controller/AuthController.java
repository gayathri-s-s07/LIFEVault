package com.lifevault.controller;

import com.lifevault.dto.auth.AuthResponse;
import com.lifevault.dto.auth.LoginRequest;
import com.lifevault.dto.auth.RegisterRequest;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.AuthResult;
import com.lifevault.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "lifevault_refresh";

    private final AuthService authService;
    private final boolean secureCookie;
    private final Duration refreshTokenTtl;

    public AuthController(
            AuthService authService,
            @Value("${lifevault.auth.cookie-secure:true}") boolean secureCookie,
            @Value("${lifevault.auth.refresh-token-ttl:PT30D}") Duration refreshTokenTtl
    ) {
        this.authService = authService;
        this.secureCookie = secureCookie;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest servletRequest
    ) {
        return authResponse(HttpStatus.CREATED, authService.register(request, userAgent(servletRequest)));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest
    ) {
        return authResponse(HttpStatus.OK, authService.login(request, userAgent(servletRequest)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken
    ) {
        return authResponse(HttpStatus.OK, authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthPrincipal principal) {
        authService.logout(principal.userId(), principal.sessionId());
        return ResponseEntity.noContent().header("Set-Cookie", clearedRefreshCookie().toString()).build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal AuthPrincipal principal) {
        authService.logoutAll(principal.userId());
        return ResponseEntity.noContent().header("Set-Cookie", clearedRefreshCookie().toString()).build();
    }

    @GetMapping("/me")
    public AuthResponse.AuthenticatedUser currentUser(@AuthenticationPrincipal AuthPrincipal principal) {
        return authService.getCurrentUser(principal.userId());
    }

    private ResponseEntity<AuthResponse> authResponse(HttpStatus status, AuthResult result) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, result.refreshToken())
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(refreshTokenTtl)
                .build();
        return ResponseEntity.status(status)
                .header("Set-Cookie", cookie.toString())
                .body(result.response());
    }

    private ResponseCookie clearedRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(Duration.ZERO)
                .build();
    }

    private static String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }
}
