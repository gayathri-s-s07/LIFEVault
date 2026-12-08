package com.lifevault.dto.document;

import com.lifevault.entity.VaultNotification;

import java.time.LocalDateTime;

public record NotificationResponse(
        String id,
        String type,
        String title,
        String body,
        String resourceType,
        String resourceId,
        boolean read,
        LocalDateTime createdAt
) {
    public static NotificationResponse from(VaultNotification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getNotificationType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getResourceType(),
                notification.getResourceId(),
                notification.getReadAt() != null,
                notification.getCreatedAt()
        );
    }
}
