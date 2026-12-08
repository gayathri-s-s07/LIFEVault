package com.lifevault.repository;

import com.lifevault.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, String> {

    List<Category> findAllByOwnerIdOrSystemTrueOrderByNameAsc(String ownerId);

    Optional<Category> findByIdAndOwnerId(String id, String ownerId);

    Optional<Category> findByOwnerIdAndNameIgnoreCase(String ownerId, String name);
}
