package com.lifevault.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "expiry_reminders")
public class ExpiryReminder {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "document_id", length = 36, nullable = false)
    private String documentId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "days_before_expiry", nullable = false)
    private short daysBeforeExpiry;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "last_sent_at")
    private LocalDateTime lastSentAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ExpiryReminder() {
    }

    public ExpiryReminder(String id, String documentId, String userId, short daysBeforeExpiry) {
        this.id = id;
        this.documentId = documentId;
        this.userId = userId;
        this.daysBeforeExpiry = daysBeforeExpiry;
    }

    @PrePersist
    void initializeTimestamp() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(ZoneOffset.UTC);
        }
    }

    public String getId() {
        return id;
    }

    public String getDocumentId() {
        return documentId;
    }

    public String getUserId() {
        return userId;
    }

    public short getDaysBeforeExpiry() {
        return daysBeforeExpiry;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public LocalDateTime getLastSentAt() {
        return lastSentAt;
    }

    public void markSent(LocalDateTime sentAt) {
        this.lastSentAt = sentAt;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
