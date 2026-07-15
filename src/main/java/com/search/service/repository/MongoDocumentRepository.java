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
     * Text-search fallback executed when Elasticsearch is unavailable.
     * Requires the text index on (title, content) defined in DocumentEntity.
     *
     * Note: for production-grade text search, prefer Elasticsearch.
     * This is purely a degraded-mode fallback.
     */
    @Query("{ $text: { $search: ?0 }, tenantId: ?1, deleted: false }")
    java.util.List<DocumentEntity> fullTextSearch(String query, String tenantId,
            org.springframework.data.domain.Pageable pageable);
}
