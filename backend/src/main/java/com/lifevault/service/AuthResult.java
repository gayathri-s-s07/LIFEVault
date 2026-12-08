package com.lifevault.service;

import com.lifevault.dto.auth.AuthResponse;

public record AuthResult(AuthResponse response, String refreshToken) {
}
