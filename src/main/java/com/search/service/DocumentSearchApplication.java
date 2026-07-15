package com.search.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the Distributed Document Search Service.
 *
 * Architecture overview:
 *  - MongoDB  : source-of-truth, sharded by {tenantId, id}
 *  - Elasticsearch: full-text search engine with tenant routing
 *  - Redis    : L2 cache (documents 30 min, searches 5 min)
 *  - RabbitMQ : async replication via Transactional Outbox pattern
 *  - Zipkin   : distributed trace collection
 */
@SpringBootApplication
@EnableCaching
@EnableScheduling
public class DocumentSearchApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocumentSearchApplication.class, args);
    }
}
