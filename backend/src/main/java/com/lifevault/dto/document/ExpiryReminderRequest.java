package com.lifevault.dto.document;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ExpiryReminderRequest(
        @NotNull @Min(1) @Max(3650) Integer daysBeforeExpiry
) {
}
