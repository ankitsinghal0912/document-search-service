package com.search.service.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.client.model.changestream.ChangeStreamDocument;
import com.mongodb.client.model.changestream.FullDocument;
import com.mongodb.client.model.changestream.OperationType;
import com.search.service.repository.dto.DocumentEntity;
import com.search.service.model.enums.ActionType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.mongodb.core.messaging.ChangeStreamRequest;
import org.springframework.data.mongodb.core.messaging.MessageListener;
import org.springframework.data.mongodb.core.messaging.MessageListenerContainer;
import org.springframework.data.mongodb.core.messaging.Subscription;
import org.springframework.stereotype.Component;

/**
 * MongoDB Change Data Capture (CDC) Listener.
 * Tails the MongoDB Oplog change stream for mutations in the 'documents' collection,
 * and pushes corresponding index/delete tasks onto the RabbitMQ exchange.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MongoCDCListener implements CommandLineRunner {

    private final MessageListenerContainer listenerContainer;
    private final RabbitTemplate          rabbitTemplate;
    private final ObjectMapper            objectMapper;

    @Override
    public void run(String... args) {
        log.info("Starting MongoDB Change Stream CDC listener for collection: documents");

        MessageListener<ChangeStreamDocument<Document>, DocumentEntity> listener = message -> {
            try {
                DocumentEntity doc = message.getBody();
                if (doc == null) {
                    log.warn("Received change stream event with null body.");
                    return;
                }

                String tenantId = doc.getTenantId();
                String docId = doc.getId();
                
                // Get raw ChangeStreamDocument to extract operation type if needed
                ChangeStreamDocument<Document> raw = message.getRaw();
                OperationType opType = raw != null ? raw.getOperationType() : null;

                // Construct IndexEvent depending on transaction mutation type
                IndexEvent indexEvent = new IndexEvent();
                indexEvent.setTenantId(tenantId);
                indexEvent.setDocumentId(docId);

                boolean isDelete = doc.isDeleted() || (opType == OperationType.DELETE);
                if (isDelete) {
                    indexEvent.setActionType(ActionType.DELETE);
                    indexEvent.setDocumentJson(null);
                } else {
                    indexEvent.setActionType(ActionType.UPDATE);
                    indexEvent.setDocumentJson(objectMapper.writeValueAsString(doc));
                }

                log.info("CDC Event Captured: docId={}, operation={}, tenant={}",
                        docId, indexEvent.getActionType(), tenantId);

                // Publish to RabbitMQ exchange
                String routingKey = "document.routing." + tenantId;
                rabbitTemplate.convertAndSend("document-exchange", routingKey, indexEvent);

            } catch (Exception e) {
                log.error("Failed to parse or forward CDC Change Stream event", e);
            }
        };

        // Create ChangeStreamRequest with UPDATE_LOOKUP to get full documents on update events
        ChangeStreamRequest<DocumentEntity> request = ChangeStreamRequest.builder(listener)
                .collection("documents")
                .fullDocumentLookup(FullDocument.UPDATE_LOOKUP)
                .build();

        Subscription subscription = listenerContainer.register(request, DocumentEntity.class);
        log.info("MongoDB CDC listener registered successfully. Active status: {}", subscription.isActive());
    }
}
