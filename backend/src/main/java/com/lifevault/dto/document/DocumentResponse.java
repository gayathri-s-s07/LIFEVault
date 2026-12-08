package com.lifevault.dto.document;

import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record DocumentResponse(
        String id,
        String title,
        String originalFilename,
        String mimeType,
        String fileExtension,
        long sizeBytes,
        String sha256,
        LocalDate expiryDate,
        DocumentStatus status,
        boolean favorite,
        String categoryId,
        String folderId,
        List<String> tags,
        LocalDateTime lastAccessedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static DocumentResponse from(Document document) {
        return new DocumentResponse(
                document.getId(),
                document.getTitle(),
                document.getOriginalFilename(),
                document.getMimeType(),
                document.getFileExtension(),
                document.getSizeBytes(),
                document.getSha256(),
                document.getExpiryDate(),
                document.getDocumentStatus(),
                document.isFavorite(),
                document.getCategoryId(),
                document.getFolderId(),
                document.getTags().stream().map(tag -> tag.getName()).sorted().toList(),
                document.getLastAccessedAt(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );
    }
}
