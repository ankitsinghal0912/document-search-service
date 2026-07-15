package com.search.service.repository;

import com.search.service.repository.dto.OutboxEventEntity;
import com.search.service.model.enums.OutboxStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * Repository for the Transactional Outbox collection.
 * Used by the OutboxScheduler to find and process pending events.
 */
public interface OutboxEventRepository extends MongoRepository<OutboxEventEntity, String> {

    /**
     * Fetch at most 50 PENDING events ordered by createdAt ascending.
     * The batch size (50) balances memory usage against scheduling latency.
     */
    List<OutboxEventEntity> findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus status);
}
