package com.lifevault.dto.document;

import com.lifevault.entity.ExpiryReminder;

import java.time.LocalDateTime;

public record ExpiryReminderResponse(
        String id,
        String documentId,
        int daysBeforeExpiry,
        boolean enabled,
        LocalDateTime lastSentAt
) {
    public static ExpiryReminderResponse from(ExpiryReminder reminder) {
        return new ExpiryReminderResponse(
                reminder.getId(),
                reminder.getDocumentId(),
                reminder.getDaysBeforeExpiry(),
                reminder.isEnabled(),
                reminder.getLastSentAt()
        );
    }
}
