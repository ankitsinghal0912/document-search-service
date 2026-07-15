package com.search.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

/**
 * Entry point for the Distributed Document Search Service.
 *
 * Architecture overview:
 *  - MongoDB  : source-of-truth, sharded by {tenantId, id}
 *  - Elasticsearch: full-text search engine with tenant routing
 *  - Redis    : L2 cache (documents 30 min, searches 5 min)
 *  - RabbitMQ : async replication via MongoDB Change Streams (CDC)
 *  - Zipkin   : distributed trace collection
 */
@SpringBootApplication
@EnableCaching
public class DocumentSearchApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocumentSearchApplication.class, args);
    }
}
