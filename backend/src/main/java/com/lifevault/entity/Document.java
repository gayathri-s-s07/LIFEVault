package com.lifevault.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "documents")
public class Document {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "owner_id", length = 36, nullable = false)
    private String ownerId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "category_id", length = 36)
    private String categoryId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "folder_id", length = 36)
    private String folderId;

    @ManyToMany
    @JoinTable(
            name = "document_tags",
            joinColumns = @JoinColumn(name = "document_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id")
    )
    private Set<Tag> tags = new LinkedHashSet<>();

    @Column(name = "title", length = 240, nullable = false)
    private String title;

    @Column(name = "original_filename", length = 255, nullable = false)
    private String originalFilename;

    @Column(name = "storage_key", length = 180, nullable = false, unique = true)
    private String storageKey;

    @Column(name = "encrypted_data_key", length = 512, nullable = false)
    private byte[] encryptedDataKey;

    @Column(name = "encryption_key_version", length = 80, nullable = false)
    private String encryptionKeyVersion;

    @Column(name = "mime_type", length = 127, nullable = false)
    private String mimeType;

    @Column(name = "file_extension", length = 12, nullable = false)
    private String fileExtension;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "sha256", length = 64, nullable = false)
    private String sha256;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_status", length = 16, nullable = false)
    private DocumentStatus documentStatus = DocumentStatus.ACTIVE;

    @Column(name = "is_favorite", nullable = false)
    private boolean favorite;

    @Column(name = "last_accessed_at")
    private LocalDateTime lastAccessedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Document() {
    }

    public Document(
            String id,
            String ownerId,
            String title,
            String originalFilename,
            String storageKey,
            byte[] encryptedDataKey,
            String encryptionKeyVersion,
            String mimeType,
            String fileExtension,
            long sizeBytes,
            String sha256
    ) {
        this.id = id;
        this.ownerId = ownerId;
        this.title = title;
        this.originalFilename = originalFilename;
        this.storageKey = storageKey;
        this.encryptedDataKey = encryptedDataKey.clone();
        this.encryptionKeyVersion = encryptionKeyVersion;
        this.mimeType = mimeType;
        this.fileExtension = fileExtension;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
    }

    @PrePersist
    void initializeTimestamps() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void updateTimestamp() {
        updatedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public String getId() {
        return id;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public String getFolderId() {
        return folderId;
    }

    public Set<Tag> getTags() {
        return tags;
    }

    public String getTitle() {
        return title;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public byte[] getEncryptedDataKey() {
        return encryptedDataKey.clone();
    }

    public String getEncryptionKeyVersion() {
        return encryptionKeyVersion;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getFileExtension() {
        return fileExtension;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public DocumentStatus getDocumentStatus() {
        return documentStatus;
    }

    public boolean isFavorite() {
        return favorite;
    }

    public LocalDateTime getLastAccessedAt() {
        return lastAccessedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void rename(String title) {
        this.title = title;
    }

    public void organize(String categoryId, String folderId) {
        this.categoryId = categoryId;
        this.folderId = folderId;
    }

    public void setExpiryDate(LocalDate expiryDate) {
        this.expiryDate = expiryDate;
    }

    public void setDocumentStatus(DocumentStatus documentStatus) {
        this.documentStatus = documentStatus;
    }

    public void setFavorite(boolean favorite) {
        this.favorite = favorite;
    }

    public void setTags(Set<Tag> tags) {
        this.tags.clear();
        this.tags.addAll(tags);
    }

    public void setLastAccessedAt(LocalDateTime lastAccessedAt) {
        this.lastAccessedAt = lastAccessedAt;
    }
}
