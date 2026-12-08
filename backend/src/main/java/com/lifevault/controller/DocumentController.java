package com.lifevault.controller;

import com.lifevault.dto.document.DocumentContent;
import com.lifevault.dto.document.DocumentOrganizationRequest;
import com.lifevault.dto.document.DocumentResponse;
import com.lifevault.dto.document.DocumentTagsRequest;
import com.lifevault.dto.document.FavoriteRequest;
import com.lifevault.dto.document.PageResponse;
import com.lifevault.dto.document.RenameDocumentRequest;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.security.AuthPrincipal;
import com.lifevault.service.DocumentService;
import com.lifevault.service.TagService;
import com.lifevault.service.VaultOrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final TagService tagService;
    private final VaultOrganizationService organizationService;

    public DocumentController(
            DocumentService documentService,
            TagService tagService,
            VaultOrganizationService organizationService
    ) {
        this.documentService = documentService;
        this.tagService = tagService;
        this.organizationService = organizationService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<DocumentResponse>> upload(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam("files") List<MultipartFile> files
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.upload(principal.userId(), files));
    }

    @GetMapping
    public PageResponse<DocumentResponse> search(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String folderId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Boolean favorite,
            @RequestParam(required = false) LocalDate expiryFrom,
            @RequestParam(required = false) LocalDate expiryTo,
            @RequestParam(defaultValue = "ACTIVE") DocumentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "created") String sortBy,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        return documentService.search(
                principal.userId(),
                status,
                q,
                categoryId,
                folderId,
                favorite,
                tag,
                expiryFrom,
                expiryTo,
                page,
                size,
                sortBy,
                direction
        );
    }

    @GetMapping("/{documentId}")
    public DocumentResponse get(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId
    ) {
        return documentService.get(principal.userId(), documentId);
    }

    @PatchMapping("/{documentId}")
    public DocumentResponse rename(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId,
            @Valid @RequestBody RenameDocumentRequest request
    ) {
        return documentService.rename(principal.userId(), documentId, request.title());
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> trash(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId
    ) {
        documentService.moveToRecycleBin(principal.userId(), documentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{documentId}/restore")
    public DocumentResponse restore(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId
    ) {
        return documentService.restore(principal.userId(), documentId);
    }

    @PostMapping("/{documentId}/archive")
    public DocumentResponse archive(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId
    ) {
        return documentService.archive(principal.userId(), documentId);
    }

    @PostMapping("/{documentId}/unarchive")
    public DocumentResponse unarchive(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId
    ) {
        return documentService.unarchive(principal.userId(), documentId);
    }

    @PutMapping("/{documentId}/favorite")
    public DocumentResponse setFavorite(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId,
            @Valid @RequestBody FavoriteRequest request
    ) {
        return documentService.setFavorite(principal.userId(), documentId, request.favorite());
    }

    @PutMapping("/{documentId}/tags")
    public DocumentResponse setTags(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId,
            @Valid @RequestBody DocumentTagsRequest request
    ) {
        return tagService.setDocumentTags(principal.userId(), documentId, request.names());
    }

    @PutMapping("/{documentId}/organization")
    public DocumentResponse organize(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId,
            @Valid @RequestBody DocumentOrganizationRequest request
    ) {
        return organizationService.organizeDocument(principal.userId(), documentId, request);
    }

    @GetMapping("/{documentId}/content")
    public ResponseEntity<byte[]> content(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String documentId,
            @RequestParam(defaultValue = "false") boolean download
    ) {
        DocumentContent content = documentService.content(principal.userId(), documentId);
        boolean forceDownload = download || "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                .equals(content.mimeType());
        ContentDisposition disposition = ContentDisposition
                .builder(forceDownload ? "attachment" : "inline")
                .filename(content.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.mimeType()))
                .contentLength(content.bytes().length)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(content.bytes());
    }
}
