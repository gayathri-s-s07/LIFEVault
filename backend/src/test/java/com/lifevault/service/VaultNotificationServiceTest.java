package com.lifevault.service;

import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.ExpiryReminder;
import com.lifevault.entity.VaultNotification;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.ExpiryReminderRepository;
import com.lifevault.repository.VaultNotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VaultNotificationServiceTest {

    @Mock
    private VaultNotificationRepository notificationRepository;

    @Mock
    private ExpiryReminderRepository reminderRepository;

    @Mock
    private DocumentRepository documentRepository;

    private VaultNotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new VaultNotificationService(
                notificationRepository,
                reminderRepository,
                documentRepository,
                Clock.fixed(Instant.parse("2029-12-02T08:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void dueRemindersCreateOwnerScopedNotificationsAndRecordDispatchTime() {
        ExpiryReminder reminder = new ExpiryReminder("reminder-id", "document-id", "owner-id", (short) 30);
        Document document = document("2030-01-01");
        when(reminderRepository.findDue(LocalDate.parse("2029-12-02"))).thenReturn(List.of(reminder));
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED))
                .thenReturn(Optional.of(document));
        when(notificationRepository.save(any(VaultNotification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        int created = notificationService.createDueExpiryNotifications();

        assertEquals(1, created);
        assertNotNull(reminder.getLastSentAt());
        verify(notificationRepository).save(org.mockito.ArgumentMatchers.argThat(notification ->
                notification.getUserId().equals("owner-id")
                        && notification.getBody().contains("expires in 30 days")));
    }

    @Test
    void reminderIsNotSentBeforeItsConfiguredDueDate() {
        ExpiryReminder reminder = new ExpiryReminder("reminder-id", "document-id", "owner-id", (short) 1);
        Document document = document("2030-01-01");
        when(reminderRepository.findDue(any(LocalDate.class)))
                .thenReturn(List.of(reminder));
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED))
                .thenReturn(Optional.of(document));

        assertEquals(0, notificationService.createDueExpiryNotifications());

        assertNull(reminder.getLastSentAt());
        verify(notificationRepository, never()).save(any(VaultNotification.class));
    }

    @Test
    void documentExpiringTodayCreatesAnAlertWithoutAConfiguredReminder() {
        Document document = document("2029-12-02");
        when(documentRepository.findAllByDocumentStatusAndExpiryDateLessThanEqual(
                DocumentStatus.ACTIVE,
                LocalDate.parse("2029-12-02")
        )).thenReturn(List.of(document));
        when(notificationRepository.existsByUserIdAndNotificationTypeAndResourceIdAndBodyContaining(
                "owner-id", "DOCUMENT_EXPIRED", "document-id", "2029-12-02"))
                .thenReturn(false);
        when(notificationRepository.save(any(VaultNotification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(1, notificationService.createDueExpiryNotifications());

        verify(notificationRepository).save(org.mockito.ArgumentMatchers.argThat(notification ->
                notification.getNotificationType().equals("DOCUMENT_EXPIRED")
                        && notification.getTitle().equals("Document expires today")
                        && notification.getBody().contains("expires today")));
    }

    @Test
    void alreadyNotifiedExpiredDocumentDoesNotCreateAnotherAlert() {
        Document document = document("2029-12-01");
        when(documentRepository.findAllByDocumentStatusAndExpiryDateLessThanEqual(
                DocumentStatus.ACTIVE,
                LocalDate.parse("2029-12-02")
        )).thenReturn(List.of(document));
        when(notificationRepository.existsByUserIdAndNotificationTypeAndResourceIdAndBodyContaining(
                "owner-id", "DOCUMENT_EXPIRED", "document-id", "2029-12-01"))
                .thenReturn(true);

        assertEquals(0, notificationService.createDueExpiryNotifications());

        verify(notificationRepository, never()).save(any(VaultNotification.class));
    }

    private Document document(String expiryDate) {
        Document document = new Document(
                "document-id",
                "owner-id",
                "Travel policy",
                "policy.pdf",
                "storage-key",
                new byte[] {1},
                "v1",
                "application/pdf",
                "pdf",
                1,
                "b".repeat(64)
        );
        document.setExpiryDate(LocalDate.parse(expiryDate));
        return document;
    }
}
