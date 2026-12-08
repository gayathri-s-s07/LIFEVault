package com.lifevault.dto.auth;

import java.time.LocalDateTime;

public record SessionResponse(
        String id,
        String userAgent,
        LocalDateTime createdAt,
        LocalDateTime expiresAt,
        boolean current
) {
}
