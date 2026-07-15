package com.search.service.model.enums;

/**
 * Represents the type of action recorded in the Transactional Outbox,
 * and subsequently consumed by the Elasticsearch indexing pipeline.
 */
public enum ActionType {
    CREATE,
    UPDATE,
    DELETE
}
