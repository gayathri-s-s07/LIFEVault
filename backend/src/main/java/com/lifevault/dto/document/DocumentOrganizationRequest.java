package com.lifevault.dto.document;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DocumentOrganizationRequest(
        @Size(max = 36) String categoryId,
        @Size(max = 36) String folderId,
        LocalDate expiryDate
) {
}
