package com.lifevault.repository;

import com.lifevault.entity.UserSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserSessionRepository extends JpaRepository<UserSession, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from UserSession s where s.refreshTokenHash = :tokenHash")
    Optional<UserSession> findByRefreshTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<UserSession> findByIdAndUserIdAndRevokedAtIsNullAndExpiresAtAfter(
            String id,
            String userId,
            LocalDateTime now
    );

    Optional<UserSession> findByIdAndUserId(String id, String userId);

    List<UserSession> findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
            String userId,
            LocalDateTime now
    );

    @Modifying
    @Query("""
            update UserSession s
            set s.revokedAt = :revokedAt
            where s.userId = :userId and s.revokedAt is null
            """)
    int revokeAllForUser(@Param("userId") String userId, @Param("revokedAt") LocalDateTime revokedAt);
}
