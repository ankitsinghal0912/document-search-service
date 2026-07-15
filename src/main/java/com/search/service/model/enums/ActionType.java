package com.search.service.model.enums;

/**
 * Represents the type of action captured by the MongoDB Change Stream (CDC),
 * and subsequently consumed by the Elasticsearch indexing pipeline.
 */
public enum ActionType {
    CREATE,
    UPDATE,
    DELETE
}
