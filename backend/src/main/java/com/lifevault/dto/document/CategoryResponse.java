package com.lifevault.dto.document;

import com.lifevault.entity.Category;

public record CategoryResponse(String id, String name, String icon, boolean system) {
    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getIcon(), category.isSystem());
    }
}
