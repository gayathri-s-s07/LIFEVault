package com.lifevault.dto.document;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DocumentTagsRequest(
        @NotNull @Size(max = 20) List<@NotNull @Size(max = 60) String> names
) {
}
