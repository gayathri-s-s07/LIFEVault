package com.lifevault.service;

import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import com.lifevault.entity.Tag;
import com.lifevault.exception.ApiException;
import com.lifevault.repository.DocumentRepository;
import com.lifevault.repository.TagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TagServiceTest {

    @Mock
    private TagRepository tagRepository;

    @Mock
    private DocumentRepository documentRepository;

    private TagService tagService;

    @BeforeEach
    void setUp() {
        tagService = new TagService(tagRepository, documentRepository);
    }

    @Test
    void tagAssignmentOnlyFindsTagsOwnedByTheAuthenticatedUser() {
        Document document = document();
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "owner-id", DocumentStatus.TRASHED)).thenReturn(Optional.of(document));
        when(tagRepository.findAllByOwnerIdAndNames("owner-id", Set.of("tax"))).thenReturn(List.of());
        when(tagRepository.save(any(Tag.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = tagService.setDocumentTags("owner-id", "document-id", List.of("Tax"));

        assertEquals(List.of("Tax"), response.tags());
        verify(tagRepository).findAllByOwnerIdAndNames("owner-id", Set.of("tax"));
    }

    @Test
    void tagAssignmentCannotResolveDocumentsOwnedByAnotherUser() {
        when(documentRepository.findByIdAndOwnerIdAndDocumentStatusNot(
                "document-id", "requesting-user", DocumentStatus.TRASHED)).thenReturn(Optional.empty());

        assertThrows(ApiException.class,
                () -> tagService.setDocumentTags("requesting-user", "document-id", List.of("private")));

        verify(tagRepository, never()).findAllByOwnerIdAndNames(any(), any());
        verify(tagRepository, never()).save(any(Tag.class));
    }

    private static Document document() {
        return new Document(
                "document-id",
                "owner-id",
                "Tax return",
                "tax-return.pdf",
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
