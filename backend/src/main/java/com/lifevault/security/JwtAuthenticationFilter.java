package com.lifevault.security;

import com.lifevault.entity.User;
import com.lifevault.entity.UserStatus;
import com.lifevault.repository.UserRepository;
import com.lifevault.repository.UserSessionRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserSessionRepository sessionRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this.jwtService = jwtService;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(7).trim();
            Optional<JwtService.AccessClaims> claims = jwtService.parseAccessToken(token);
            claims.ifPresent(accessClaims -> authenticateIfSessionIsActive(accessClaims, request));
        }
        filterChain.doFilter(request, response);
    }

    private void authenticateIfSessionIsActive(JwtService.AccessClaims claims, HttpServletRequest request) {
        LocalDateTime now = LocalDateTime.now(clock);
        boolean activeSession = sessionRepository
                .findByIdAndUserIdAndRevokedAtIsNullAndExpiresAtAfter(claims.sessionId(), claims.userId(), now)
                .isPresent();
        if (!activeSession) {
            return;
        }

        Optional<User> activeUser = userRepository.findById(claims.userId())
                .filter(user -> user.getStatus() == UserStatus.ACTIVE);
        activeUser.ifPresent(user -> {
            AuthPrincipal principal = new AuthPrincipal(user.getId(), claims.sessionId(), user.getEmail());
            UsernamePasswordAuthenticationToken authentication =
                    UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        });
    }
}
