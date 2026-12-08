package com.lifevault.service;

import com.lifevault.dto.document.DocumentResponse;
import com.lifevault.dto.document.TagRequest;
import com.lifevault.dto.document.TagResponse;
import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.Tag;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.TagRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TagService {

    private final TagRepository tagRepository;
    private final DocumentRepository documentRepository;

    public TagService(TagRepository tagRepository, DocumentRepository documentRepository) {
        this.tagRepository = tagRepository;
        this.documentRepository = documentRepository;
    }

    @Transactional(readOnly = true)
    public List<TagResponse> list(String ownerId) {
        return tagRepository.findAllByOwnerIdOrderByNameAsc(ownerId).stream()
                .map(TagResponse::from)
                .toList();
    }

    @Transactional
    public TagResponse create(String ownerId, TagRequest request) {
        String name = request.name().strip();
        if (name.isBlank() || name.length() > 60) {
            throw badRequest("INVALID_TAG", "Tag names must contain between 1 and 60 characters.");
        }
        if (tagRepository.findByOwnerIdAndNameIgnoreCase(ownerId, name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "TAG_ALREADY_EXISTS", "A tag with this name already exists.");
        }
        return TagResponse.from(tagRepository.save(new Tag(UUID.randomUUID().toString(), ownerId, name)));
    }

    @Transactional
    public void delete(String ownerId, String tagId) {
        Tag tag = tagRepository.findByIdAndOwnerId(tagId, ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TAG_NOT_FOUND", "Tag not found."));
        tagRepository.delete(tag);
    }

    @Transactional
    public DocumentResponse setDocumentTags(String ownerId, String documentId, List<String> requestedNames) {
        if (requestedNames == null || requestedNames.size() > 20) {
            throw badRequest("INVALID_TAGS", "A document can have at most 20 tags.");
        }

        Map<String, String> namesByNormalizedValue = new LinkedHashMap<>();
        for (String requestedName : requestedNames) {
            if (requestedName == null) {
                throw badRequest("INVALID_TAG", "Tag names cannot be empty.");
            }
            String name = requestedName.strip();
            if (name.isBlank() || name.length() > 60) {
                throw badRequest("INVALID_TAG", "Tag names must contain between 1 and 60 characters.");
            }
            namesByNormalizedValue.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
        }

        Document document = documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                        documentId, ownerId, DocumentStatus.TRASHED)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document not found."));

        Set<Tag> matchingTags = namesByNormalizedValue.isEmpty()
                ? new LinkedHashSet<>()
                : new LinkedHashSet<>(tagRepository.findAllByOwnerIdAndNames(
                        ownerId, namesByNormalizedValue.keySet()));
        Set<String> foundNames = new LinkedHashSet<>();
        for (Tag tag : matchingTags) {
            foundNames.add(tag.getName().toLowerCase(Locale.ROOT));
        }

        List<Tag> updatedTags = new ArrayList<>(matchingTags);
        for (Map.Entry<String, String> entry : namesByNormalizedValue.entrySet()) {
            if (!foundNames.contains(entry.getKey())) {
                Tag tag = tagRepository.save(new Tag(UUID.randomUUID().toString(), ownerId, entry.getValue()));
                updatedTags.add(tag);
            }
        }
        document.setTags(new LinkedHashSet<>(updatedTags));
        return DocumentResponse.from(document);
    }

    private static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
