package com.search.service.messaging;

import com.search.service.model.enums.ActionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Message contract sent from the MongoCDCListener to RabbitMQ
 * and consumed by the IndexingConsumer.
 *
 * For CREATE/UPDATE: documentJson contains the full JSON of the MongoDocument.
 * For DELETE:        documentJson is null; only documentId and tenantId matter.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IndexEvent implements Serializable {

    private String tenantId;
    private String documentId;
    private ActionType actionType;

    /** JSON-serialised MongoDocument. Null for DELETE events. */
    private String documentJson;
}
