package com.lifevault.dto.document;

import com.lifevault.entity.Folder;

import java.time.LocalDateTime;

public record FolderResponse(
        String id,
        String name,
        String parentFolderId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static FolderResponse from(Folder folder) {
        return new FolderResponse(
                folder.getId(),
                folder.getName(),
                folder.getParentFolderId(),
                folder.getCreatedAt(),
                folder.getUpdatedAt()
        );
    }
}
