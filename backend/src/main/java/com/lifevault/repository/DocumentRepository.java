package com.lifevault.repository;

import com.lifevault.entity.Document;
import com.lifevault.entity.DocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, String> {

    @Query("""
            select d from Document d
            where d.ownerId = :ownerId
              and (:status is null or d.documentStatus = :status)
              and (:query is null or
                   lower(d.title) like lower(concat('%', :query, '%')) or
                   lower(d.originalFilename) like lower(concat('%', :query, '%')))
              and (:categoryId is null or d.categoryId = :categoryId)
              and (:folderId is null or d.folderId = :folderId)
              and (:favorite is null or d.favorite = :favorite)
              and (:expiryFrom is null or d.expiryDate >= :expiryFrom)
              and (:expiryTo is null or d.expiryDate <= :expiryTo)
              and (:tagName is null or exists (
                   select t.id from Document taggedDocument join taggedDocument.tags t
                   where taggedDocument.id = d.id
                     and t.ownerId = :ownerId
                     and lower(t.name) = lower(:tagName)))
            """)
    Page<Document> searchOwned(
            @Param("ownerId") String ownerId,
            @Param("status") DocumentStatus status,
            @Param("query") String query,
            @Param("categoryId") String categoryId,
            @Param("folderId") String folderId,
            @Param("favorite") Boolean favorite,
            @Param("expiryFrom") LocalDate expiryFrom,
            @Param("expiryTo") LocalDate expiryTo,
            @Param("tagName") String tagName,
            Pageable pageable
    );

    Optional<Document> findByIdAndOwnerId(String id, String ownerId);

    List<Document> findAllByDocumentStatusAndExpiryDateLessThanEqual(
            DocumentStatus documentStatus,
            LocalDate expiryDate
    );

    Optional<Document> findByIdAndOwnerIdAndDocumentStatusNot(
            String id,
            String ownerId,
            DocumentStatus documentStatus
    );

    boolean existsByOwnerIdAndSha256AndDocumentStatusNot(
            String ownerId,
            String sha256,
            DocumentStatus documentStatus
    );
}
