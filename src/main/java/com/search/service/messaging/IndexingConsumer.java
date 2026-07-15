package com.search.service.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.search.service.repository.ESRepository;
import com.search.service.repository.dto.ESDocumentEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ consumer that executes Elasticsearch index/delete operations by delegating to ESRepository.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IndexingConsumer {

    private final ESRepository esRepository;
    private final ObjectMapper objectMapper;

    @RabbitListener(queues = "${app.rabbitmq.queue}")
    public void handleIndexEvent(IndexEvent event) {
        log.info("Received index event: action={} docId={} tenant={}",
                event.getActionType(), event.getDocumentId(), event.getTenantId());

        try {
            switch (event.getActionType()) {
                case CREATE, UPDATE -> indexDocument(event);
                case DELETE         -> deleteDocument(event);
            }
        } catch (Exception e) {
            log.error("Failed to process index event for docId={}: {}",
                    event.getDocumentId(), e.getMessage(), e);
            // Re-throw so Spring AMQP retries then routes to DLX
            throw new RuntimeException("Elasticsearch indexing failed", e);
        }
    }

    // ─── Index (CREATE / UPDATE) ───────────────────────────────────────────────

    private void indexDocument(IndexEvent event) throws Exception {
        ESDocumentEntity esDoc = objectMapper.readValue(event.getDocumentJson(), ESDocumentEntity.class);
        esRepository.indexDocument(esDoc, event.getTenantId());
        log.info("Successfully requested index via ESRepository for id={} tenant={}", esDoc.getId(), event.getTenantId());
    }

    // ─── Delete ───────────────────────────────────────────────────────────────

    private void deleteDocument(IndexEvent event) throws Exception {
        esRepository.deleteDocument(event.getDocumentId(), event.getTenantId());
        log.info("Successfully requested delete via ESRepository for id={} tenant={}", event.getDocumentId(), event.getTenantId());
    }
}
