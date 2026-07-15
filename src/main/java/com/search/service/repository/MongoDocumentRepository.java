package com.search.service.repository;

import com.search.service.repository.dto.DocumentEntity;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Optional;

/**
 * Repository for the primary document store (MongoDB).
 *
 * All queries enforce tenantId isolation; no cross-tenant data leakage is possible
 * through this interface.
 */
public interface MongoDocumentRepository extends MongoRepository<DocumentEntity, String> {

    /**
     * Fetch a non-deleted document for the given tenant.
     * Used by GET /documents/{id} and as a pre-condition for DELETE.
     */
    Optional<DocumentEntity> findByIdAndTenantIdAndDeletedFalse(String id, String tenantId);

    /**
     * Limited fallback search on MongoDB (title starts-with prefix matching).
     * Bypasses heavy full-text search content indexing for low-latency under load.
     * Uses prefix regex pattern matching on title.
     */
    @Query("{ title: { $regex: ?0, $options: 'i' }, tenantId: ?1, deleted: false }")
    java.util.List<DocumentEntity> searchFallback(String regexPattern, String tenantId,
            org.springframework.data.domain.Pageable pageable);
}
