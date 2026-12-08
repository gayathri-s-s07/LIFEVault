package com.lifevault.service;

import com.lifevault.dto.document.CategoryRequest;
import com.lifevault.dto.document.CategoryResponse;
import com.lifevault.dto.document.DocumentOrganizationRequest;
import com.lifevault.dto.document.DocumentResponse;
import com.lifevault.dto.document.FolderRenameRequest;
import com.lifevault.dto.document.FolderRequest;
import com.lifevault.dto.document.FolderResponse;
import com.lifevault.entity.Category;
import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.Folder;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.CategoryRepository;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.FolderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class VaultOrganizationService {

    private final CategoryRepository categoryRepository;
    private final FolderRepository folderRepository;
    private final DocumentRepository documentRepository;

    public VaultOrganizationService(
            CategoryRepository categoryRepository,
            FolderRepository folderRepository,
            DocumentRepository documentRepository
    ) {
        this.categoryRepository = categoryRepository;
        this.folderRepository = folderRepository;
        this.documentRepository = documentRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(String ownerId) {
        return categoryRepository.findAllByOwnerIdOrSystemTrueOrderByNameAsc(ownerId).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional
    public CategoryResponse createCategory(String ownerId, CategoryRequest request) {
        String name = requiredName(request.name(), 80, "category");
        if (categoryRepository.findByOwnerIdAndNameIgnoreCase(ownerId, name).isPresent()) {
            throw conflict("CATEGORY_ALREADY_EXISTS", "A category with this name already exists.");
        }
        String icon = request.icon() == null || request.icon().isBlank() ? null : request.icon().strip();
        return CategoryResponse.from(categoryRepository.save(
                new Category(UUID.randomUUID().toString(), ownerId, name, icon)));
    }

    @Transactional
    public CategoryResponse renameCategory(String ownerId, String categoryId, CategoryRequest request) {
        Category category = categoryRepository.findByIdAndOwnerId(categoryId, ownerId)
                .orElseThrow(() -> notFound("CATEGORY_NOT_FOUND", "Category not found."));
        String name = requiredName(request.name(), 80, "category");
        categoryRepository.findByOwnerIdAndNameIgnoreCase(ownerId, name)
                .filter(existing -> !existing.getId().equals(categoryId))
                .ifPresent(existing -> {
                    throw conflict("CATEGORY_ALREADY_EXISTS", "A category with this name already exists.");
                });
        String icon = request.icon() == null || request.icon().isBlank() ? null : request.icon().strip();
        category.update(name, icon);
        return CategoryResponse.from(category);
    }

    @Transactional
    public void deleteCategory(String ownerId, String categoryId) {
        Category category = categoryRepository.findByIdAndOwnerId(categoryId, ownerId)
                .orElseThrow(() -> notFound("CATEGORY_NOT_FOUND", "Category not found."));
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public List<FolderResponse> listFolders(String ownerId) {
        return folderRepository.findAllByOwnerIdOrderByNameAsc(ownerId).stream()
                .map(FolderResponse::from)
                .toList();
    }

    @Transactional
    public FolderResponse createFolder(String ownerId, FolderRequest request) {
        String name = requiredName(request.name(), 120, "folder");
        String parentId = blankToNull(request.parentFolderId());
        if (parentId != null) {
            folderRepository.findByIdAndOwnerId(parentId, ownerId)
                    .orElseThrow(() -> notFound("PARENT_FOLDER_NOT_FOUND", "Parent folder not found."));
        }
        if (folderRepository.existsByOwnerIdAndParentFolderIdAndNameIgnoreCase(ownerId, parentId, name)) {
            throw conflict("FOLDER_ALREADY_EXISTS", "A folder with this name already exists in that location.");
        }
        return FolderResponse.from(folderRepository.save(
                new Folder(UUID.randomUUID().toString(), ownerId, parentId, name)));
    }

    @Transactional
    public FolderResponse renameFolder(String ownerId, String folderId, FolderRenameRequest request) {
        Folder folder = folderRepository.findByIdAndOwnerId(folderId, ownerId)
                .orElseThrow(() -> notFound("FOLDER_NOT_FOUND", "Folder not found."));
        String name = requiredName(request.name(), 120, "folder");
        if (folderRepository.existsByOwnerIdAndParentFolderIdAndNameIgnoreCase(
                ownerId, folder.getParentFolderId(), name)
                && !folder.getName().equalsIgnoreCase(name)) {
            throw conflict("FOLDER_ALREADY_EXISTS", "A folder with this name already exists in that location.");
        }
        folder.rename(name);
        return FolderResponse.from(folder);
    }

    @Transactional
    public void deleteFolder(String ownerId, String folderId) {
        Folder folder = folderRepository.findByIdAndOwnerId(folderId, ownerId)
                .orElseThrow(() -> notFound("FOLDER_NOT_FOUND", "Folder not found."));
        folderRepository.delete(folder);
    }

    @Transactional
    public DocumentResponse organizeDocument(
            String ownerId,
            String documentId,
            DocumentOrganizationRequest request
    ) {
        Document document = documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                        documentId, ownerId, DocumentStatus.TRASHED)
                .orElseThrow(() -> notFound("DOCUMENT_NOT_FOUND", "Document not found."));

        String categoryId = blankToNull(request.categoryId());
        if (categoryId != null) {
            categoryRepository.findByIdAndOwnerId(categoryId, ownerId)
                    .or(() -> categoryRepository.findById(categoryId).filter(Category::isSystem))
                    .orElseThrow(() -> notFound("CATEGORY_NOT_FOUND", "Category not found."));
        }

        String folderId = blankToNull(request.folderId());
        if (folderId != null) {
            folderRepository.findByIdAndOwnerId(folderId, ownerId)
                    .orElseThrow(() -> notFound("FOLDER_NOT_FOUND", "Folder not found."));
        }

        document.organize(categoryId, folderId);
        document.setExpiryDate(request.expiryDate());
        return DocumentResponse.from(document);
    }

    private static String requiredName(String value, int maxLength, String type) {
        String name = value == null ? "" : value.strip();
        if (name.isBlank() || name.length() > maxLength) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_" + type.toUpperCase(),
                    "The " + type + " name must contain between 1 and " + maxLength + " characters."
            );
        }
        return name;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message);
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
