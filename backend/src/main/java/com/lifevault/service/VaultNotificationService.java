package com.lifevault.service;

import com.lifevault.dto.document.NotificationResponse;
import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.ExpiryReminder;
import com.lifevault.entity.VaultNotification;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.ExpiryReminderRepository;
import com.lifevault.repository.VaultNotificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class VaultNotificationService {

    private final VaultNotificationRepository notificationRepository;
    private final ExpiryReminderRepository reminderRepository;
    private final DocumentRepository documentRepository;
    private final Clock clock;

    @Autowired
    public VaultNotificationService(
            VaultNotificationRepository notificationRepository,
            ExpiryReminderRepository reminderRepository,
            DocumentRepository documentRepository
    ) {
        this(notificationRepository, reminderRepository, documentRepository, Clock.systemUTC());
    }

    VaultNotificationService(
            VaultNotificationRepository notificationRepository,
            ExpiryReminderRepository reminderRepository,
            DocumentRepository documentRepository,
            Clock clock
    ) {
        this.notificationRepository = notificationRepository;
        this.reminderRepository = reminderRepository;
        this.documentRepository = documentRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list(String userId) {
        return notificationRepository.findTop100ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(String userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationResponse markRead(String userId, String notificationId) {
        VaultNotification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Notification not found."
                ));
        notification.markRead(LocalDateTime.now(clock));
        return NotificationResponse.from(notification);
    }

    @Transactional
    public int createDueExpiryNotifications() {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.systemDefault()));
        LocalDateTime now = LocalDateTime.now(clock);
        List<ExpiryReminder> dueReminders = reminderRepository.findDue(today);
        int created = 0;
        for (ExpiryReminder reminder : dueReminders) {
            Document document = documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                    reminder.getDocumentId(),
                    reminder.getUserId(),
                    DocumentStatus.TRASHED
            ).orElse(null);
            if (document == null || document.getDocumentStatus() != DocumentStatus.ACTIVE
                    || document.getExpiryDate() == null) {
                continue;
            }
            LocalDate reminderDate = document.getExpiryDate().minusDays(reminder.getDaysBeforeExpiry());
            if (reminderDate.isAfter(today)) {
                continue;
            }
            if (!document.getExpiryDate().isAfter(today)) {
                reminder.markSent(now);
                continue;
            }

            long daysUntilExpiry = ChronoUnit.DAYS.between(today, document.getExpiryDate());
            String interval = daysUntilExpiry == 1 ? "1 day" : daysUntilExpiry + " days";
            String body = "\"" + document.getTitle() + "\" expires in " + interval
                    + " (" + document.getExpiryDate() + ").";
            notificationRepository.save(new VaultNotification(
                    UUID.randomUUID().toString(),
                    reminder.getUserId(),
                    "DOCUMENT_EXPIRY",
                    "Document expiry reminder",
                    body,
                    "DOCUMENT",
                    document.getId()
            ));
            reminder.markSent(now);
            created++;
        }

        for (Document document : documentRepository.findAllByDocumentStatusAndExpiryDateLessThanEqual(
                DocumentStatus.ACTIVE,
                today
        )) {
            boolean expired = document.getExpiryDate().isBefore(today);
            String title = expired ? "Document expired" : "Document expires today";
            String body = expired
                    ? "\"" + document.getTitle() + "\" expired on " + document.getExpiryDate() + "."
                    : "\"" + document.getTitle() + "\" expires today.";
            if (notificationRepository.existsByUserIdAndNotificationTypeAndResourceIdAndBodyContaining(
                    document.getOwnerId(),
                    "DOCUMENT_EXPIRED",
                    document.getId(),
                    document.getExpiryDate().toString()
            )) {
                continue;
            }
            notificationRepository.save(new VaultNotification(
                    UUID.randomUUID().toString(),
                    document.getOwnerId(),
                    "DOCUMENT_EXPIRED",
                    title,
                    body,
                    "DOCUMENT",
                    document.getId()
            ));
            created++;
        }
        return created;
    }
}
