package com.lifevault.dto.document;

import jakarta.validation.constraints.NotNull;

public record ExpiryReminderEnabledRequest(@NotNull Boolean enabled) {
}
