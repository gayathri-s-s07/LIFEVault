package com.lifevault.service;

import com.lifevault.dto.auth.AuthResponse;
import com.lifevault.dto.auth.LoginRequest;
import com.lifevault.dto.auth.RegisterRequest;
import com.lifevault.dto.auth.SessionResponse;
import com.lifevault.entity.User;
import com.lifevault.entity.UserProfile;
import com.lifevault.entity.UserSession;
import com.lifevault.entity.UserStatus;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.UserProfileRepository;
import com.lifevault.repository.UserRepository;
import com.lifevault.repository.UserSessionRepository;
import com.lifevault.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;
    private final Duration refreshTokenTtl;

    public AuthService(
            UserRepository userRepository,
            UserProfileRepository profileRepository,
            UserSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            Clock clock,
            @Value("${lifevault.auth.refresh-token-ttl:PT30D}") Duration refreshTokenTtl
    ) {
        if (refreshTokenTtl.isZero() || refreshTokenTtl.isNegative()) {
            throw new IllegalStateException("The refresh-token lifetime must be positive.");
        }
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    @Transactional
    public AuthResult register(RegisterRequest request, String userAgent) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED", "An account already exists for this email.");
        }
        validateBcryptPasswordLength(request.password());

        String userId = UUID.randomUUID().toString();
        User user = new User(
                userId,
                email,
                passwordEncoder.encode(request.password()),
                UserStatus.ACTIVE,
                false
        );
        userRepository.save(user);
        profileRepository.save(new UserProfile(userId, request.displayName().strip()));
        return createSession(user, request.displayName().strip(), userAgent);
    }

    @Transactional
    public AuthResult login(LoginRequest request, String userAgent) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmail(email)
                .filter(candidate -> candidate.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(AuthService::invalidCredentials);
        validateBcryptPasswordLength(request.password());
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }

        user.setLastLoginAt(LocalDateTime.now(clock));
        String displayName = profileRepository.findById(user.getId())
                .map(UserProfile::getDisplayName)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT,
                        "PROFILE_MISSING",
                        "The account profile is unavailable."
                ));
        return createSession(user, displayName, userAgent);
    }

    @Transactional
    public AuthResult refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw invalidCredentials();
        }
        LocalDateTime now = LocalDateTime.now(clock);
        UserSession session = sessionRepository.findByRefreshTokenHashForUpdate(hashToken(refreshToken))
                .filter(candidate -> candidate.getRevokedAt() == null && candidate.getExpiresAt().isAfter(now))
                .orElseThrow(AuthService::invalidCredentials);
        User user = userRepository.findById(session.getUserId())
                .filter(candidate -> candidate.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(AuthService::invalidCredentials);
        String nextRefreshToken = createRefreshToken();
        session.rotateRefreshToken(hashToken(nextRefreshToken), now.plus(refreshTokenTtl));
        String displayName = profileRepository.findById(user.getId())
                .map(UserProfile::getDisplayName)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT,
                        "PROFILE_MISSING",
                        "The account profile is unavailable."
                ));
        return new AuthResult(createResponse(user, displayName, session.getId()), nextRefreshToken);
    }

    @Transactional
    public void logout(String userId, String sessionId) {
        sessionRepository.findByIdAndUserId(sessionId, userId)
                .ifPresent(session -> session.revoke(LocalDateTime.now(clock)));
    }

    @Transactional
    public void logoutAll(String userId) {
        sessionRepository.revokeAllForUser(userId, LocalDateTime.now(clock));
    }

    @Transactional
    public void revokeSession(String userId, String sessionId) {
        UserSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found."));
        if (session.getRevokedAt() == null) {
            session.revoke(LocalDateTime.now(clock));
        }
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listSessions(String userId, String currentSessionId) {
        return sessionRepository
                .findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                        userId,
                        LocalDateTime.now(clock)
                )
                .stream()
                .map(session -> new SessionResponse(
                        session.getId(),
                        session.getUserAgent(),
                        session.getCreatedAt(),
                        session.getExpiresAt(),
                        session.getId().equals(currentSessionId)
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public AuthResponse.AuthenticatedUser getCurrentUser(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Account not found."));
        UserProfile profile = profileRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "PROFILE_MISSING", "The account profile is unavailable."));
        return new AuthResponse.AuthenticatedUser(user.getId(), user.getEmail(), profile.getDisplayName());
    }

    private AuthResult createSession(User user, String displayName, String userAgent) {
        LocalDateTime now = LocalDateTime.now(clock);
        String refreshToken = createRefreshToken();
        String sessionId = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(
                sessionId,
                user.getId(),
                hashToken(refreshToken),
                limitUserAgent(userAgent),
                now.plus(refreshTokenTtl),
                now
        ));
        return new AuthResult(createResponse(user, displayName, sessionId), refreshToken);
    }

    private AuthResponse createResponse(User user, String displayName, String sessionId) {
        return new AuthResponse(
                jwtService.createAccessToken(user.getId(), sessionId),
                "Bearer",
                jwtService.getAccessTokenTtlSeconds(),
                new AuthResponse.AuthenticatedUser(user.getId(), user.getEmail(), displayName)
        );
    }

    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String limitUserAgent(String userAgent) {
        if (userAgent == null) {
            return null;
        }
        return userAgent.length() <= 512 ? userAgent : userAgent.substring(0, 512);
    }

    private static void validateBcryptPasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "PASSWORD_TOO_LONG",
                    "Password must not exceed 72 UTF-8 bytes."
            );
        }
    }

    private static String createRefreshToken() {
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    }

    private static String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is invalid.");
    }
}
