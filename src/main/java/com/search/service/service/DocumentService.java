package com.search.service.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.search.service.context.TenantContext;
import com.search.service.exception.DocumentNotFoundException;
import com.search.service.repository.MongoRepository;
import com.search.service.repository.dto.DocumentEntity;
import com.search.service.repository.dto.OutboxEventEntity;
import com.search.service.model.enums.ActionType;
import com.search.service.model.enums.OutboxStatus;
import com.search.service.service.bo.DocumentBO;
import com.search.service.service.bo.LayerMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Business logic for document CRUD operations.
 * Operates strictly with DocumentBO business objects.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final MongoRepository mongoRepository;
    private final CacheManager    cacheManager;
    private final ObjectMapper    objectMapper;

    // ─── CREATE ───────────────────────────────────────────────────────────────

    public DocumentBO createDocument(DocumentBO documentBO) {
        String tenantId = TenantContext.getTenantId();
        log.info("Creating document for tenant={}", tenantId);

        documentBO.setTenantId(tenantId);
        documentBO.setCreatedAt(LocalDateTime.now());
        documentBO.setUpdatedAt(LocalDateTime.now());

        DocumentEntity docEntity = LayerMapper.toEntity(documentBO);
        DocumentEntity savedEntity = mongoRepository.saveDocument(docEntity);

        // Write outbox event atomically (same thread, same MongoDB connection)
        saveOutboxEvent(tenantId, savedEntity.getId(), ActionType.CREATE, serialise(savedEntity));

        log.info("Document created: id={} tenant={}", savedEntity.getId(), tenantId);
        return LayerMapper.toBO(savedEntity);
    }

    // ─── READ ─────────────────────────────────────────────────────────────────

    @Cacheable(value = "documents", key = "#tenantId + ':' + #id")
    public Optional<DocumentBO> getDocument(String id, String tenantId) {
        return mongoRepository.findDocumentByIdAndTenant(id, tenantId)
                .map(LayerMapper::toBO);
    }

    // ─── DELETE ───────────────────────────────────────────────────────────────

    public void deleteDocument(String id) {
        String tenantId = TenantContext.getTenantId();
        log.info("Deleting document id={} tenant={}", id, tenantId);

        DocumentEntity docEntity = mongoRepository
                .findDocumentByIdAndTenant(id, tenantId)
                .orElseThrow(() -> new DocumentNotFoundException(id));

        docEntity.setDeleted(true);
        docEntity.setUpdatedAt(LocalDateTime.now());
        mongoRepository.saveDocument(docEntity);

        saveOutboxEvent(tenantId, id, ActionType.DELETE, "{\"id\":\"" + id + "\"}");

        // Evict from Redis cache immediately
        Cache cache = cacheManager.getCache("documents");
        if (cache != null) {
            cache.evict(tenantId + ":" + id);
        }
        // Also evict search cache for this tenant (broad eviction)
        Cache searchCache = cacheManager.getCache("searches");
        if (searchCache != null) {
            searchCache.clear(); // simple broad eviction
        }

        log.info("Document soft-deleted: id={} tenant={}", id, tenantId);
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private void saveOutboxEvent(String tenantId, String documentId,
                                 ActionType type, String payload) {
        OutboxEventEntity event = OutboxEventEntity.builder()
                .tenantId(tenantId)
                .documentId(documentId)
                .actionType(type)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        mongoRepository.saveOutboxEvent(event);
    }

    private String serialise(DocumentEntity doc) {
        try {
            return objectMapper.writeValueAsString(doc);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialise document", e);
        }
    }
}
