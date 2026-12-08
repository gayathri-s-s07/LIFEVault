package com.lifevault.service;

import com.lifevault.dto.document.DocumentContent;
import com.lifevault.dto.document.DocumentResponse;
import com.lifevault.dto.document.PageResponse;
import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DocumentService.class);
    private static final long MAX_FILE_BYTES = 25L * 1024 * 1024;
    private static final long MAX_BATCH_BYTES = 100L * 1024 * 1024;
    private static final int MAX_BATCH_FILES = 20;
    private static final Map<String, String> SUPPORTED_TYPES = Map.of(
            "pdf", "application/pdf",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "created", "createdAt",
            "updated", "updatedAt",
            "title", "title",
            "size", "sizeBytes",
            "accessed", "lastAccessedAt"
    );

    private final DocumentRepository documentRepository;
    private final EncryptedFileStorage fileStorage;
    private final Tika tika;
    private final Clock clock;

    public DocumentService(
            DocumentRepository documentRepository,
            EncryptedFileStorage fileStorage,
            Clock clock
    ) {
        this.documentRepository = documentRepository;
        this.fileStorage = fileStorage;
        this.tika = new Tika();
        this.clock = clock;
    }

    @Transactional
    public List<DocumentResponse> upload(String ownerId, List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw badRequest("EMPTY_UPLOAD", "Choose at least one file to upload.");
        }
        if (files.size() > MAX_BATCH_FILES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "TOO_MANY_FILES", "Upload at most 20 files at a time.");
        }

        List<DocumentResponse> results = new ArrayList<>(files.size());
        long totalBytes = 0;
        for (MultipartFile file : files) {
            String filename = safeFilename(file.getOriginalFilename());
            String extension = extensionOf(filename);
            String expectedMimeType = SUPPORTED_TYPES.get(extension);
            if (expectedMimeType == null) {
                throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_FILE_TYPE",
                        "Only PDF, JPG, PNG, and DOCX files are supported.");
            }
            if (file.isEmpty()) {
                throw badRequest("EMPTY_FILE", "Empty files cannot be added to the vault.");
            }
            if (file.getSize() > MAX_FILE_BYTES) {
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "INVALID_FILE_SIZE",
                        "Each document must be no larger than 25 MiB.");
            }
            totalBytes += file.getSize();
            if (totalBytes > MAX_BATCH_BYTES) {
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "UPLOAD_BATCH_TOO_LARGE",
                        "The combined upload size must not exceed 100 MiB.");
            }

            String detectedMimeType = detectMimeType(file, filename);
            if (!expectedMimeType.equals(detectedMimeType)) {
                throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FILE_CONTENT_MISMATCH",
                        "The file extension does not match its detected content type.");
            }

            byte[] plaintext = readBytes(file);
            try {
                if (plaintext.length == 0) {
                    throw badRequest("EMPTY_FILE", "Empty files cannot be added to the vault.");
                }
                if (plaintext.length > MAX_FILE_BYTES) {
                    throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "INVALID_FILE_SIZE",
                            "Each document must be no larger than 25 MiB.");
                }
                totalBytes += plaintext.length - file.getSize();
                if (totalBytes > MAX_BATCH_BYTES) {
                    throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "UPLOAD_BATCH_TOO_LARGE",
                            "The combined upload size must not exceed 100 MiB.");
                }
                String sha256 = sha256(plaintext);
                if (documentRepository.existsByOwnerIdAndSha256AndDocumentStatusNot(
                        ownerId,
                        sha256,
                        DocumentStatus.TRASHED
                )) {
                    throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_DOCUMENT",
                            "An identical document already exists in this vault.");
                }

                EncryptedFileStorage.StoredFile storedFile = fileStorage.store(plaintext);
                registerRollbackCleanup(storedFile.storageKey());
                Document document = new Document(
                        UUID.randomUUID().toString(),
                        ownerId,
                        filename,
                        filename,
                        storedFile.storageKey(),
                        storedFile.encryptedDataKey(),
                        storedFile.encryptionKeyVersion(),
                        detectedMimeType,
                        extension,
                        plaintext.length,
                        sha256
                );
                results.add(DocumentResponse.from(documentRepository.save(document)));
            } finally {
                Arrays.fill(plaintext, (byte) 0);
            }
        }
        return List.copyOf(results);
    }

    @Transactional(readOnly = true)
    public PageResponse<DocumentResponse> search(
            String ownerId,
            DocumentStatus status,
            String query,
            String categoryId,
            String folderId,
            Boolean favorite,
            String tagName,
            LocalDate expiryFrom,
            LocalDate expiryTo,
            int page,
            int size,
            String sortBy,
            String direction
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw badRequest("INVALID_PAGE", "Page must be non-negative and size must be between 1 and 100.");
        }
        if (query != null && query.length() > 200) {
            throw badRequest("QUERY_TOO_LONG", "Search text must not exceed 200 characters.");
        }
        if (tagName != null && tagName.length() > 60) {
            throw badRequest("TAG_FILTER_TOO_LONG", "Tag filter must not exceed 60 characters.");
        }
        if ((categoryId != null && categoryId.length() > 36)
                || (folderId != null && folderId.length() > 36)) {
            throw badRequest("INVALID_ORGANIZATION_FILTER", "Category and folder identifiers must not exceed 36 characters.");
        }
        if (expiryFrom != null && expiryTo != null && expiryFrom.isAfter(expiryTo)) {
            throw badRequest("INVALID_EXPIRY_RANGE", "Expiry start date must be on or before the end date.");
        }
        String sortProperty = SORT_FIELDS.get(sortBy);
        if (sortProperty == null) {
            throw badRequest("INVALID_SORT", "The requested sort field is not supported.");
        }
        Sort.Direction sortDirection;
        try {
            sortDirection = Sort.Direction.fromString(direction);
        } catch (IllegalArgumentException exception) {
            throw badRequest("INVALID_SORT_DIRECTION", "Sort direction must be asc or desc.");
        }
        String normalizedQuery = query == null || query.isBlank() ? null : query.strip();
        String normalizedCategoryId = blankToNull(categoryId);
        String normalizedFolderId = blankToNull(folderId);
        String normalizedTag = blankToNull(tagName);
        Pageable pageable = PageRequest.of(page, size, Sort.by(sortDirection, sortProperty));
        Page<Document> results = documentRepository.searchOwned(
                ownerId,
                status,
                normalizedQuery,
                normalizedCategoryId,
                normalizedFolderId,
                favorite,
                expiryFrom,
                expiryTo,
                normalizedTag,
                pageable
        );
        return PageResponse.from(results, DocumentResponse::from);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    @Transactional
    public DocumentResponse get(String ownerId, String documentId) {
        Document document = findOwned(ownerId, documentId);
        document.setLastAccessedAt(LocalDateTime.now(clock));
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentResponse rename(String ownerId, String documentId, String title) {
        Document document = findNotTrashed(ownerId, documentId);
        String normalizedTitle = title == null ? "" : title.strip();
        if (normalizedTitle.isBlank() || normalizedTitle.length() > 240) {
            throw badRequest("INVALID_TITLE", "Title must contain between 1 and 240 characters.");
        }
        document.rename(normalizedTitle);
        return DocumentResponse.from(document);
    }

    @Transactional
    public void moveToRecycleBin(String ownerId, String documentId) {
        findOwned(ownerId, documentId).setDocumentStatus(DocumentStatus.TRASHED);
    }

    @Transactional
    public DocumentResponse restore(String ownerId, String documentId) {
        Document document = findOwned(ownerId, documentId);
        if (document.getDocumentStatus() != DocumentStatus.TRASHED) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCUMENT_NOT_TRASHED",
                    "Only a document in the recycle bin can be restored.");
        }
        document.setDocumentStatus(DocumentStatus.ACTIVE);
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentResponse archive(String ownerId, String documentId) {
        Document document = findNotTrashed(ownerId, documentId);
        document.setDocumentStatus(DocumentStatus.ARCHIVED);
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentResponse unarchive(String ownerId, String documentId) {
        Document document = findNotTrashed(ownerId, documentId);
        if (document.getDocumentStatus() != DocumentStatus.ARCHIVED) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCUMENT_NOT_ARCHIVED",
                    "Only an archived document can be moved back to the active vault.");
        }
        document.setDocumentStatus(DocumentStatus.ACTIVE);
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentResponse setFavorite(String ownerId, String documentId, boolean favorite) {
        Document document = findNotTrashed(ownerId, documentId);
        document.setFavorite(favorite);
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentContent content(String ownerId, String documentId) {
        Document document = documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                        documentId,
                        ownerId,
                        DocumentStatus.TRASHED
                )
                .orElseThrow(DocumentService::notFound);
        document.setLastAccessedAt(LocalDateTime.now(clock));
        return new DocumentContent(
                document.getOriginalFilename(),
                document.getMimeType(),
                fileStorage.read(document)
        );
    }

    private Document findOwned(String ownerId, String documentId) {
        return documentRepository.findByIdAndOwnerId(documentId, ownerId)
                .orElseThrow(DocumentService::notFound);
    }

    private Document findNotTrashed(String ownerId, String documentId) {
        return documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                        documentId,
                        ownerId,
                        DocumentStatus.TRASHED
                )
                .orElseThrow(DocumentService::notFound);
    }

    private String detectMimeType(MultipartFile file, String filename) {
        try (var input = file.getInputStream()) {
            return tika.detect(input, filename);
        } catch (IOException exception) {
            throw badRequest("FILE_READ_FAILED", "The uploaded file could not be read.");
        }
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw badRequest("FILE_READ_FAILED", "The uploaded file could not be read.");
        }
    }

    private static String safeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw badRequest("INVALID_FILENAME", "The uploaded file must have a filename.");
        }
        String pathless = originalFilename.replace('\\', '/');
        String filename = pathless.substring(pathless.lastIndexOf('/') + 1)
                .replaceAll("[\\p{Cntrl}]", "_")
                .strip();
        if (filename.isBlank() || filename.length() > 255) {
            throw badRequest("INVALID_FILENAME", "Filename must contain between 1 and 255 characters.");
        }
        return filename;
    }

    private static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 1 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private void registerRollbackCleanup(String storageKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Document uploads require an active transaction.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    try {
                        fileStorage.delete(storageKey);
                    } catch (RuntimeException exception) {
                        LOGGER.error("Failed to remove a document file after database rollback.", exception);
                    }
                }
            }
        });
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document not found.");
    }

    private static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
