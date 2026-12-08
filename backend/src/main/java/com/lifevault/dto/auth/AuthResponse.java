package com.lifevault.dto.auth;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        AuthenticatedUser user
) {
    public record AuthenticatedUser(String id, String email, String displayName) {
    }
}
