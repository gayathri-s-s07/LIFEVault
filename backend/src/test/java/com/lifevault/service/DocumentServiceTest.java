package com.lifevault.service;

import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private EncryptedFileStorage fileStorage;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentService = new DocumentService(
                documentRepository,
                fileStorage,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void documentContentIsLookedUpByBothDocumentIdAndOwnerId() {
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id",
                "requesting-user",
                DocumentStatus.TRASHED
        )).thenReturn(Optional.empty());

        ApiException exception = assertThrows(
                ApiException.class,
                () -> documentService.content("requesting-user", "document-id")
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        verify(fileStorage, never()).read(any(Document.class));
    }

    @Test
    void documentContentIsDecryptedOnlyAfterTheOwnerScopedLookupSucceeds() {
        Document document = new Document(
                "document-id",
                "owner-id",
                "Tax record",
                "tax-record.pdf",
                "00000000-0000-0000-0000-000000000000.lv",
                new byte[60],
                "v1",
                "application/pdf",
                "pdf",
                12,
                "0".repeat(64)
        );
        byte[] expected = "private bytes".getBytes();
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id",
                "owner-id",
                DocumentStatus.TRASHED
        )).thenReturn(Optional.of(document));
        when(fileStorage.read(document)).thenReturn(expected);

        var content = documentService.content("owner-id", "document-id");

        assertEquals("tax-record.pdf", content.filename());
        assertArrayEquals(expected, content.bytes());
        assertEquals(Instant.parse("2026-01-01T00:00:00Z")
                .atZone(ZoneOffset.UTC).toLocalDateTime(), document.getLastAccessedAt());
        verify(documentRepository).findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id",
                "owner-id",
                DocumentStatus.TRASHED
        );
        verify(fileStorage).read(document);
    }

    @Test
    void searchPassesOrganizationAndExpiryFiltersToOwnerScopedRepository() {
        when(documentRepository.searchOwned(
                org.mockito.ArgumentMatchers.eq("owner-id"),
                org.mockito.ArgumentMatchers.eq(DocumentStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq("passport"),
                org.mockito.ArgumentMatchers.eq("category-id"),
                org.mockito.ArgumentMatchers.eq("folder-id"),
                org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.eq(LocalDate.parse("2026-01-01")),
                org.mockito.ArgumentMatchers.eq(LocalDate.parse("2026-12-31")),
                org.mockito.ArgumentMatchers.eq("travel"),
                any()
        )).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        documentService.search(
                "owner-id",
                DocumentStatus.ACTIVE,
                " passport ",
                "category-id",
                "folder-id",
                true,
                " travel ",
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"),
                0,
                20,
                "created",
                "desc"
        );

        verify(documentRepository).searchOwned(
                org.mockito.ArgumentMatchers.eq("owner-id"),
                org.mockito.ArgumentMatchers.eq(DocumentStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq("passport"),
                org.mockito.ArgumentMatchers.eq("category-id"),
                org.mockito.ArgumentMatchers.eq("folder-id"),
                org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.eq(LocalDate.parse("2026-01-01")),
                org.mockito.ArgumentMatchers.eq(LocalDate.parse("2026-12-31")),
                org.mockito.ArgumentMatchers.eq("travel"),
                any()
        );
    }

    @Test
    void searchRejectsReversedExpiryRanges() {
        ApiException error = assertThrows(ApiException.class, () -> documentService.search(
                "owner-id",
                DocumentStatus.ACTIVE,
                null,
                null,
                null,
                null,
                null,
                LocalDate.parse("2026-12-31"),
                LocalDate.parse("2026-01-01"),
                0,
                20,
                "created",
                "desc"
        ));

        assertEquals("INVALID_EXPIRY_RANGE", error.getCode());
        verify(documentRepository, never()).searchOwned(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                any()
        );
    }
}
