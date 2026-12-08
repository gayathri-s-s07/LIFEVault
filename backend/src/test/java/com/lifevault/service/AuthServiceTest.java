package com.lifevault.service;

import com.lifevault.dto.auth.LoginRequest;
import com.lifevault.dto.auth.RegisterRequest;
import com.lifevault.entity.User;
import com.lifevault.entity.UserProfile;
import com.lifevault.entity.UserSession;
import com.lifevault.entity.UserStatus;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.UserProfileRepository;
import com.lifevault.repository.UserRepository;
import com.lifevault.repository.UserSessionRepository;
import com.lifevault.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserProfileRepository profileRepository;

    @Mock
    private UserSessionRepository sessionRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                profileRepository,
                sessionRepository,
                passwordEncoder,
                jwtService,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC),
                Duration.ofDays(30)
        );
    }

    @Test
    void registrationNormalizesEmailAndStoresOnlyEncodedPasswordAndRefreshHash() {
        when(userRepository.existsByEmail("person@example.com")).thenReturn(false);
        when(passwordEncoder.encode("A-Strong-Password-123")).thenReturn("$2a$12$hashed-value");
        when(jwtService.createAccessToken(any(), any())).thenReturn("signed-access-token");
        when(jwtService.getAccessTokenTtlSeconds()).thenReturn(900L);

        AuthResult result = authService.register(
                new RegisterRequest("  Person@Example.com ", "A-Strong-Password-123", "  Alex Doe  "),
                "test-client"
        );

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();
        assertEquals("person@example.com", savedUser.getEmail());
        assertEquals("$2a$12$hashed-value", savedUser.getPasswordHash());
        assertEquals(UserStatus.ACTIVE, savedUser.getStatus());

        ArgumentCaptor<UserProfile> profileCaptor = ArgumentCaptor.forClass(UserProfile.class);
        verify(profileRepository).save(profileCaptor.capture());
        assertEquals("Alex Doe", profileCaptor.getValue().getDisplayName());

        ArgumentCaptor<UserSession> sessionCaptor = ArgumentCaptor.forClass(UserSession.class);
        verify(sessionRepository).save(sessionCaptor.capture());
        assertNotEquals(result.refreshToken(), sessionCaptor.getValue().getRefreshTokenHash());
        assertEquals("signed-access-token", result.response().accessToken());
        assertEquals(900L, result.response().expiresInSeconds());
    }

    @Test
    void registrationRejectsAnExistingEmailBeforeEncodingThePassword() {
        when(userRepository.existsByEmail("person@example.com")).thenReturn(true);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> authService.register(
                        new RegisterRequest("person@example.com", "A-Strong-Password-123", "Alex"),
                        null
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void loginDoesNotAuthenticateSuspendedAccounts() {
        User suspended = new User("user-id", "person@example.com", "stored-hash", UserStatus.SUSPENDED, false);
        when(userRepository.findByEmail("person@example.com")).thenReturn(Optional.of(suspended));

        ApiException exception = assertThrows(
                ApiException.class,
                () -> authService.login(
                        new LoginRequest("person@example.com", "A-Strong-Password-123"),
                        null
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
        verify(passwordEncoder, never()).matches(any(), any());
        verify(sessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void loginCreatesASessionOnlyAfterPasswordVerification() {
        User active = new User("user-id", "person@example.com", "stored-hash", UserStatus.ACTIVE, false);
        when(userRepository.findByEmail("person@example.com")).thenReturn(Optional.of(active));
        when(passwordEncoder.matches("A-Strong-Password-123", "stored-hash")).thenReturn(true);
        when(profileRepository.findById("user-id")).thenReturn(Optional.of(new UserProfile("user-id", "Alex")));
        when(jwtService.createAccessToken(any(), any())).thenReturn("signed-access-token");
        when(jwtService.getAccessTokenTtlSeconds()).thenReturn(900L);

        AuthResult result = authService.login(
                new LoginRequest("Person@Example.com", "A-Strong-Password-123"),
                "test-client"
        );

        assertEquals("signed-access-token", result.response().accessToken());
        assertEquals("person@example.com", result.response().user().email());
        assertEquals(Instant.parse("2026-01-01T00:00:00Z")
                .atZone(ZoneOffset.UTC).toLocalDateTime(), active.getLastLoginAt());
        verify(passwordEncoder).matches("A-Strong-Password-123", "stored-hash");
        verify(sessionRepository).save(any(UserSession.class));
    }

    @Test
    void loginRejectsAnIncorrectPasswordWithoutCreatingASession() {
        User active = new User("user-id", "person@example.com", "stored-hash", UserStatus.ACTIVE, false);
        when(userRepository.findByEmail("person@example.com")).thenReturn(Optional.of(active));
        when(passwordEncoder.matches("Wrong-Password-123", "stored-hash")).thenReturn(false);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> authService.login(new LoginRequest("person@example.com", "Wrong-Password-123"), null)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
        verify(sessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void refreshRotatesTheStoredHashAndReturnsANewAccessToken() {
        String oldToken = "existing-refresh-token";
        String oldHash = "91114703f9f5f51362990c0e8960eacc1fcbd1732825f34d979e8b4b93f551da";
        UserSession session = new UserSession(
                "session-id",
                "user-id",
                oldHash,
                null,
                Instant.parse("2026-02-01T00:00:00Z").atZone(ZoneOffset.UTC).toLocalDateTime(),
                Instant.parse("2026-01-01T00:00:00Z").atZone(ZoneOffset.UTC).toLocalDateTime()
        );
        User user = new User("user-id", "person@example.com", "stored-hash", UserStatus.ACTIVE, false);
        when(sessionRepository.findByRefreshTokenHashForUpdate(oldHash)).thenReturn(Optional.of(session));
        when(userRepository.findById("user-id")).thenReturn(Optional.of(user));
        when(profileRepository.findById("user-id")).thenReturn(Optional.of(new UserProfile("user-id", "Alex")));
        when(jwtService.createAccessToken("user-id", "session-id")).thenReturn("rotated-access-token");
        when(jwtService.getAccessTokenTtlSeconds()).thenReturn(900L);

        AuthResult result = authService.refresh(oldToken);

        assertTrue(result.refreshToken().length() > 30);
        assertNotEquals(oldHash, session.getRefreshTokenHash());
        assertEquals("rotated-access-token", result.response().accessToken());
    }
}
