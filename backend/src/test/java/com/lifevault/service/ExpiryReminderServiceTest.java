package com.lifevault.service;

import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.ExpiryReminderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpiryReminderServiceTest {

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private ExpiryReminderRepository reminderRepository;

    private ExpiryReminderService reminderService;

    @BeforeEach
    void setUp() {
        reminderService = new ExpiryReminderService(documentRepository, reminderRepository);
    }

    @Test
    void reminderCannotBeCreatedForAnotherUsersDocument() {
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.empty());

        ApiException error = assertThrows(
                ApiException.class,
                () -> reminderService.create("owner-id", "document-id", 30)
        );

        assertEquals("DOCUMENT_NOT_FOUND", error.getCode());
        verify(reminderRepository, never()).save(any());
    }

    @Test
    void reminderRequiresAnExpiryDate() {
        Document document = document();
        document.setExpiryDate(null);
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.of(document));

        ApiException error = assertThrows(
                ApiException.class,
                () -> reminderService.create("owner-id", "document-id", 30)
        );

        assertEquals("EXPIRY_DATE_REQUIRED", error.getCode());
        verify(reminderRepository, never()).save(any());
    }

    @Test
    void reminderIntervalsAreBoundedBeforePersistence() {
        ApiException error = assertThrows(
                ApiException.class,
                () -> reminderService.create("owner-id", "document-id", 4000)
        );

        assertEquals("INVALID_REMINDER_INTERVAL", error.getCode());
        verify(documentRepository, never()).findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED);
    }

    @Test
    void duplicateReminderIntervalsAreRejected() {
        Document document = document();
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.of(document));
        when(reminderRepository.existsByUserIdAndDocumentIdAndDaysBeforeExpiry(
                "owner-id", "document-id", (short) 30)).thenReturn(true);

        ApiException error = assertThrows(
                ApiException.class,
                () -> reminderService.create("owner-id", "document-id", 30)
        );

        assertEquals("REMINDER_ALREADY_EXISTS", error.getCode());
        verify(reminderRepository, never()).save(any());
    }

    private static Document document() {
        Document document = new Document(
                "document-id",
                "owner-id",
                "Policy",
                "policy.pdf",
                "storage-key",
                new byte[] {1},
                "v1",
                "application/pdf",
                "pdf",
                1,
                "a".repeat(64)
        );
        document.setExpiryDate(LocalDate.parse("2030-01-01"));
        return document;
    }
}
