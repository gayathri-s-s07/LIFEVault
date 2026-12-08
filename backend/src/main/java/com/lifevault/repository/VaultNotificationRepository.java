package com.lifevault.repository;

import com.lifevault.entity.VaultNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VaultNotificationRepository extends JpaRepository<VaultNotification, String> {

    List<VaultNotification> findTop100ByUserIdOrderByCreatedAtDesc(String userId);

    Optional<VaultNotification> findByIdAndUserId(String id, String userId);

    long countByUserIdAndReadAtIsNull(String userId);

    boolean existsByUserIdAndNotificationTypeAndResourceIdAndBodyContaining(
            String userId,
            String notificationType,
            String resourceId,
            String bodyText
    );
}
