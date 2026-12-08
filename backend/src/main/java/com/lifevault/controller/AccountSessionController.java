package com.lifevault.controller;

import com.lifevault.dto.auth.SessionResponse;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/account/sessions")
public class AccountSessionController {

    private final AuthService authService;

    public AccountSessionController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    public List<SessionResponse> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return authService.listSessions(principal.userId(), principal.sessionId());
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> revoke(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String sessionId
    ) {
        authService.revokeSession(principal.userId(), sessionId);
        return ResponseEntity.noContent().build();
    }
}
