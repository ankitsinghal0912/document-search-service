package com.search.service.repository;

import com.search.service.repository.dto.DocumentEntity;
import com.search.service.repository.dto.OutboxEventEntity;
import com.search.service.model.enums.OutboxStatus;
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
    private final OutboxEventRepository outboxEventRepository;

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
     * Perform FTS fallback on MongoDB.
     */
    public List<DocumentEntity> fullTextSearch(String query, String tenantId, Pageable pageable) {
        return documentRepository.fullTextSearch(query, tenantId, pageable);
    }

    /**
     * Save an Outbox event.
     */
    public OutboxEventEntity saveOutboxEvent(OutboxEventEntity event) {
        return outboxEventRepository.save(event);
    }

    /**
     * Fetch pending outbox events.
     */
    public List<OutboxEventEntity> findPendingOutboxEvents(OutboxStatus status) {
        return outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(status);
    }
}
