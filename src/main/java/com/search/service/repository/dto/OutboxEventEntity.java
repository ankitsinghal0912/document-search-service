package com.search.service.repository.dto;

import com.search.service.model.enums.ActionType;
import com.search.service.model.enums.OutboxStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Transactional Outbox record.
 * Replaces the previous OutboxEvent model.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "outbox_events")
@CompoundIndex(name = "idx_status_created", def = "{'status': 1, 'createdAt': 1}")
public class OutboxEventEntity {

    @Id
    private String id;

    private String tenantId;
    private String documentId;
    private ActionType actionType;

    /** JSON-serialised DocumentEntity payload (or minimal delete marker). */
    private String payload;

    @Indexed
    private OutboxStatus status;

    /** Number of failed publish attempts. Reset to 0 on PROCESSED. */
    @Builder.Default
    private int retryCount = 0;

    private LocalDateTime createdAt;
    private LocalDateTime processedAt;
}
