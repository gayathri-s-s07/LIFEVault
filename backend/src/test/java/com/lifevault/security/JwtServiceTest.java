package com.lifevault.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    @Test
    void accessTokenRoundTripsIdentityAndRejectsTampering() {
        String secret = Base64.getEncoder().encodeToString(new byte[32]);
        JwtService jwtService = new JwtService(
                secret,
                Duration.ofMinutes(15),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        );

        String token = jwtService.createAccessToken("user-id", "session-id");

        JwtService.AccessClaims claims = jwtService.parseAccessToken(token).orElseThrow();
        assertEquals("user-id", claims.userId());
        assertEquals("session-id", claims.sessionId());
        assertTrue(jwtService.parseAccessToken(token + "tampered").isEmpty());
    }
}
