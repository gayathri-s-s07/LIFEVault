package com.lifevault.service;

import com.lifevault.dto.document.ExpiryReminderResponse;
import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.ExpiryReminder;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.ExpiryReminderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ExpiryReminderService {

    private final DocumentRepository documentRepository;
    private final ExpiryReminderRepository reminderRepository;

    public ExpiryReminderService(
            DocumentRepository documentRepository,
            ExpiryReminderRepository reminderRepository
    ) {
        this.documentRepository = documentRepository;
        this.reminderRepository = reminderRepository;
    }

    @Transactional(readOnly = true)
    public List<ExpiryReminderResponse> list(String userId, String documentId) {
        List<ExpiryReminder> reminders;
        if (documentId == null || documentId.isBlank()) {
            reminders = reminderRepository.findAllByUserIdOrderByDocumentIdAscDaysBeforeExpiryAsc(userId);
        } else {
            requireOwnedDocument(userId, documentId.strip());
            reminders = reminderRepository.findAllByUserIdAndDocumentIdOrderByDaysBeforeExpiryAsc(
                    userId,
                    documentId.strip()
            );
        }
        return reminders.stream().map(ExpiryReminderResponse::from).toList();
    }

    @Transactional
    public ExpiryReminderResponse create(String userId, String documentId, int daysBeforeExpiry) {
        if (daysBeforeExpiry < 1 || daysBeforeExpiry > 3650) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REMINDER_INTERVAL",
                    "Reminder interval must be between 1 and 3650 days."
            );
        }
        Document document = requireOwnedDocument(userId, documentId);
        if (document.getDocumentStatus() != DocumentStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCUMENT_NOT_ACTIVE", "Only active documents can have reminders.");
        }
        if (document.getExpiryDate() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "EXPIRY_DATE_REQUIRED", "Set an expiry date before adding a reminder.");
        }
        if (reminderRepository.existsByUserIdAndDocumentIdAndDaysBeforeExpiry(
                userId, documentId, (short) daysBeforeExpiry)) {
            throw new ApiException(HttpStatus.CONFLICT, "REMINDER_ALREADY_EXISTS", "That reminder interval already exists.");
        }

        ExpiryReminder reminder = new ExpiryReminder(
                UUID.randomUUID().toString(),
                documentId,
                userId,
                (short) daysBeforeExpiry
        );
        return ExpiryReminderResponse.from(reminderRepository.save(reminder));
    }

    @Transactional
    public ExpiryReminderResponse setEnabled(
            String userId,
            String reminderId,
            boolean enabled
    ) {
        ExpiryReminder reminder = reminderRepository.findByIdAndUserId(reminderId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REMINDER_NOT_FOUND", "Reminder not found."));
        reminder.setEnabled(enabled);
        return ExpiryReminderResponse.from(reminder);
    }

    @Transactional
    public void delete(String userId, String reminderId) {
        ExpiryReminder reminder = reminderRepository.findByIdAndUserId(reminderId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REMINDER_NOT_FOUND", "Reminder not found."));
        reminderRepository.delete(reminder);
    }

    private Document requireOwnedDocument(String userId, String documentId) {
        return documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                        documentId, userId, DocumentStatus.TRASHED)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "DOCUMENT_NOT_FOUND",
                        "Document not found."
                ));
    }
}
