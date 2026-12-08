package com.lifevault.service;

import com.lifevault.dto.document.DocumentOrganizationRequest;
import com.lifevault.dto.document.FolderRequest;
import com.lifevault.entity.Category;
import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.Folder;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.CategoryRepository;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.FolderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VaultOrganizationServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private FolderRepository folderRepository;

    @Mock
    private DocumentRepository documentRepository;

    private VaultOrganizationService organizationService;

    @BeforeEach
    void setUp() {
        organizationService = new VaultOrganizationService(
                categoryRepository,
                folderRepository,
                documentRepository
        );
    }

    @Test
    void documentCannotBeAssignedToAnotherUsersFolder() {
        Document document = document();
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.of(document));
        when(folderRepository.findByIdAndOwnerId("foreign-folder", "owner-id")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> organizationService.organizeDocument(
                "owner-id",
                "document-id",
                new DocumentOrganizationRequest(null, "foreign-folder", null)
        ));

        assertEquals("FOLDER_NOT_FOUND", error.getCode());
        verify(folderRepository).findByIdAndOwnerId("foreign-folder", "owner-id");
        verify(documentRepository, never()).save(document);
    }

    @Test
    void documentCannotBeAssignedToAnotherUsersCategory() {
        Document document = document();
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.of(document));
        when(categoryRepository.findByIdAndOwnerId("foreign-category", "owner-id")).thenReturn(Optional.empty());
        when(categoryRepository.findById("foreign-category")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> organizationService.organizeDocument(
                "owner-id",
                "document-id",
                new DocumentOrganizationRequest("foreign-category", null, null)
        ));

        assertEquals("CATEGORY_NOT_FOUND", error.getCode());
    }

    @Test
    void childFolderCannotBeCreatedUnderAnotherUsersFolder() {
        when(folderRepository.findByIdAndOwnerId("foreign-parent", "owner-id")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> organizationService.createFolder(
                "owner-id",
                new FolderRequest("Private", "foreign-parent")
        ));

        assertEquals("PARENT_FOLDER_NOT_FOUND", error.getCode());
        verify(folderRepository, never()).save(org.mockito.ArgumentMatchers.any(Folder.class));
    }

    @Test
    void organizationAssignmentUsesOnlyAuthenticatedOwnersRecords() {
        Document document = document();
        Category category = new Category("category-id", "owner-id", "Insurance", null);
        Folder folder = new Folder("folder-id", "owner-id", null, "Home");
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.of(document));
        when(categoryRepository.findByIdAndOwnerId("category-id", "owner-id")).thenReturn(Optional.of(category));
        when(folderRepository.findByIdAndOwnerId("folder-id", "owner-id")).thenReturn(Optional.of(folder));

        var result = organizationService.organizeDocument(
                "owner-id",
                "document-id",
                new DocumentOrganizationRequest("category-id", "folder-id", LocalDate.parse("2030-01-01"))
        );

        assertEquals("category-id", result.categoryId());
        assertEquals("folder-id", result.folderId());
        assertEquals(LocalDate.parse("2030-01-01"), result.expiryDate());
    }

    private static Document document() {
        return new Document(
                "document-id",
                "owner-id",
                "Insurance policy",
                "policy.pdf",
                "00000000-0000-0000-0000-000000000000.lv",
                new byte[60],
                "v1",
                "application/pdf",
                "pdf",
                12,
                "0".repeat(64)
        );
    }
}
