package com.lifevault.dto.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FolderRenameRequest(@NotBlank @Size(max = 120) String name) {
}
