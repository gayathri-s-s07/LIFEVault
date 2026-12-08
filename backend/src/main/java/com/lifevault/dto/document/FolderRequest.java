package com.lifevault.dto.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FolderRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 36) String parentFolderId
) {
}
