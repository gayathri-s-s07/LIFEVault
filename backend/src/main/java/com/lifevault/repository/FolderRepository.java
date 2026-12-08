package com.lifevault.repository;

import com.lifevault.entity.Folder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FolderRepository extends JpaRepository<Folder, String> {

    List<Folder> findAllByOwnerIdOrderByNameAsc(String ownerId);

    Optional<Folder> findByIdAndOwnerId(String id, String ownerId);

    boolean existsByOwnerIdAndParentFolderIdAndNameIgnoreCase(
            String ownerId,
            String parentFolderId,
            String name
    );
}
