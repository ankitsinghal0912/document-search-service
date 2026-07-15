package com.search.service.repository;

import com.search.service.repository.dto.DocumentEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Dedicated Repository for MongoDB operations, separating the query/persistence logic
 * from the Service layer.
 */
@Repository
@RequiredArgsConstructor
public class MongoRepository {

    private final MongoDocumentRepository documentRepository;

    /**
     * Save a document to the primary store.
     */
    public DocumentEntity saveDocument(DocumentEntity doc) {
        return documentRepository.save(doc);
    }

    /**
     * Find a non-deleted document by ID and tenant.
     */
    public Optional<DocumentEntity> findDocumentByIdAndTenant(String id, String tenantId) {
        return documentRepository.findByIdAndTenantIdAndDeletedFalse(id, tenantId);
    }

    /**
     * Perform fast prefix starts-with search on MongoDB (fallback path).
     */
    public List<DocumentEntity> fallbackSearch(String query, String tenantId, Pageable pageable) {
        String regexPattern = "^" + escapeRegex(query);
        return documentRepository.searchFallback(regexPattern, tenantId, pageable);
    }

    private String escapeRegex(String query) {
        if (query == null) return "";
        return query.replaceAll("([\\\\\\.\\*\\+\\?\\^\\$\\(\\)\\[\\]\\{\\}\\!\\|\\=])", "\\\\$1");
    }
}
