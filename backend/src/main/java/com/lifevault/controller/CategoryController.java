package com.lifevault.controller;

import com.lifevault.dto.document.CategoryRequest;
import com.lifevault.dto.document.CategoryResponse;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.VaultOrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final VaultOrganizationService organizationService;

    public CategoryController(VaultOrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public List<CategoryResponse> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return organizationService.listCategories(principal.userId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CategoryRequest request
    ) {
        return organizationService.createCategory(principal.userId(), request);
    }

    @PatchMapping("/{categoryId}")
    public CategoryResponse rename(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String categoryId,
            @Valid @RequestBody CategoryRequest request
    ) {
        return organizationService.renameCategory(principal.userId(), categoryId, request);
    }

    @DeleteMapping("/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String categoryId
    ) {
        organizationService.deleteCategory(principal.userId(), categoryId);
    }
}
