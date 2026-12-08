package com.lifevault.repository;

import com.lifevault.entity.Tag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface TagRepository extends JpaRepository<Tag, String> {

    List<Tag> findAllByOwnerIdOrderByNameAsc(String ownerId);

    Optional<Tag> findByIdAndOwnerId(String id, String ownerId);

    Optional<Tag> findByOwnerIdAndNameIgnoreCase(String ownerId, String name);

    @Query("select t from Tag t where t.ownerId = :ownerId and lower(t.name) in :names")
    List<Tag> findAllByOwnerIdAndNames(
            @Param("ownerId") String ownerId,
            @Param("names") Set<String> names
    );
}
