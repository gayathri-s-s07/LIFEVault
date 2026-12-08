package com.lifevault.controller;

import com.lifevault.dto.document.FolderRenameRequest;
import com.lifevault.dto.document.FolderRequest;
import com.lifevault.dto.document.FolderResponse;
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
@RequestMapping("/api/v1/folders")
public class FolderController {

    private final VaultOrganizationService organizationService;

    public FolderController(VaultOrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public List<FolderResponse> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return organizationService.listFolders(principal.userId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FolderResponse create(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody FolderRequest request
    ) {
        return organizationService.createFolder(principal.userId(), request);
    }

    @PatchMapping("/{folderId}")
    public FolderResponse rename(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String folderId,
            @Valid @RequestBody FolderRenameRequest request
    ) {
        return organizationService.renameFolder(principal.userId(), folderId, request);
    }

    @DeleteMapping("/{folderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String folderId
    ) {
        organizationService.deleteFolder(principal.userId(), folderId);
    }
}
