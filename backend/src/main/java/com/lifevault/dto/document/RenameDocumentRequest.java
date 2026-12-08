package com.lifevault.dto.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameDocumentRequest(
        @NotBlank @Size(max = 240) String title
) {
}
