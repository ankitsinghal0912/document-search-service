package com.search.service.model.enums;

/**
 * Lifecycle status of an OutboxEvent.
 *
 * PENDING   — created, awaiting pickup by the OutboxScheduler
 * PROCESSED — successfully published to RabbitMQ
 * FAILED    — exceeded max retry attempts; requires manual intervention
 */
public enum OutboxStatus {
    PENDING,
    PROCESSED,
    FAILED
}
