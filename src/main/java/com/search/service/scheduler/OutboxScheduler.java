package com.search.service.scheduler;

import com.search.service.messaging.IndexEvent;
import com.search.service.repository.MongoRepository;
import com.search.service.repository.dto.OutboxEventEntity;
import com.search.service.model.enums.OutboxStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Transactional Outbox dispatcher.
 * Decouples the write path from messaging by polling pending OutboxEventEntities and publishing them.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxScheduler {

    private final MongoRepository mongoRepository;
    private final RabbitTemplate  rabbitTemplate;

    @Value("${app.rabbitmq.exchange}")
    private String exchange;

    @Value("${app.rabbitmq.routing-key}")
    private String routingKey;

    /** Max publish attempts before an event is marked FAILED and routed to DLQ. */
    private static final int MAX_RETRIES = 3;

    @Scheduled(fixedDelay = 500)
    public void processOutboxEvents() {
        List<OutboxEventEntity> pending = mongoRepository.findPendingOutboxEvents(OutboxStatus.PENDING);

        if (pending.isEmpty()) return;

        log.debug("Processing {} outbox events", pending.size());

        for (OutboxEventEntity event : pending) {
            try {
                IndexEvent message = IndexEvent.builder()
                        .tenantId(event.getTenantId())
                        .documentId(event.getDocumentId())
                        .actionType(event.getActionType())
                        .documentJson(event.getPayload())
                        .build();

                rabbitTemplate.convertAndSend(exchange, routingKey, message);

                event.setStatus(OutboxStatus.PROCESSED);
                event.setProcessedAt(LocalDateTime.now());
                log.debug("Published outbox event id={} action={}", event.getId(), event.getActionType());

            } catch (Exception e) {
                log.error("Failed to publish outbox event id={}: {}", event.getId(), e.getMessage());
                event.setRetryCount(event.getRetryCount() + 1);
                if (event.getRetryCount() >= MAX_RETRIES) {
                    event.setStatus(OutboxStatus.FAILED);
                    log.error("Outbox event id={} exceeded max retries, marked FAILED", event.getId());
                }
            } finally {
                mongoRepository.saveOutboxEvent(event);
            }
        }
    }
}
