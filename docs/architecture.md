# System Architecture: Distributed Document Search Service

This document describes the high-level architecture, data flows, storage choices, API contracts, and consistency models of the Distributed Document Search Service.

---

## 1. High-Level System Architecture

The service splits the high-volume write path (for durability) and the low-latency read path (for performance) into decoupled subsystems.

```mermaid
graph TD
    Client[Client Requests] --> Gateway[API Gateway / Rate Limiter]
    Gateway --> SB[Spring Boot App Service]

    %% Write Path
    SB -->|1. Write Document| Mongo[(MongoDB Source of Truth)]
    Mongo -->|2. Change Stream CDC| Listener[CDC Listener]
    Listener -->|3. Publish Event| RMQ[[RabbitMQ Queue]]
    RMQ -->|4. Consume & Index| Indexer[Async Indexer Service]
    Indexer -->|5. Index| ES[Elasticsearch Sharded Cluster]

    %% Read Path
    SB -->|1. Query Cache| Redis[(Redis Cache)]
    Redis -->|Cache Hit| Client
    SB -->|2. Cache Miss: Search| ES
    SB -->|3. Fallback: Title Prefix Search| Mongo
```

---

## 2. Key Design Decisions

### Multi-Tenancy Isolation
To handle 10M+ documents scaling horizontally without hitting shard exhaustion:
- **Shared Index with Document Routing**: A single shared index `documents` stores all tenant documents.
- **Routing Key**: The `tenantId` serves as the `_routing` key in Elasticsearch, routing all of a tenant's documents to the same physical shard to eliminate scatter-gather latency.
- **Mandatory Filter**: Every query has a term filter on `tenantId` to guarantee strict logical isolation.

### Write Path Resiliency (Change Data Capture CDC)
To guarantee at-least-once delivery of index events to Elasticsearch even during service crashes:
1. **Single Atomic Write**: The service writes only to the MongoDB `documents` collection, guaranteeing single-document atomicity on any topology.
2. **CDC Listener**: `MongoCDCListener` tails MongoDB's change stream oplog, intercepts mutations in real-time, and publishes them immediately to RabbitMQ.
3. **Consumer**: `IndexingConsumer` processes events and indexes them into ES. In case of failure, Spring AMQP automatically retries and routes them to a Dead Letter Exchange (DLX) for operator replay.

---

## 3. Storage Strategy Rationale

| Technology | Role | Rationale |
| :--- | :--- | :--- |
| **MongoDB** | Primary Storage (Source of Truth) | Offers durability, horizontal scaling (sharding), and limited fallback prefix search (strictly restricted to `title` starts-with matches to prevent CPU/memory exhaustion under load). |
| **Elasticsearch** | Search Engine (Read Path) | Advanced full-text search features: edge-ngram prefix matching, fuzzy searches, term aggregations, and query highlights. |
| **Redis** | Cache & Distributed Rate Limiting | In-memory store for high-speed L2 caching (search results: 5 min TTL, document reads: 30 min TTL) **and** globally-consistent per-tenant rate limiting via `LettuceBasedProxyManager` — token-bucket state persists across pod restarts and is uniformly enforced across all replicas. |

---

## 4. API Contracts

### A. Index Document
`POST /documents`
- **Headers**: `X-Tenant-ID: tenant1`
- **Request Body**:
  ```json
  {
    "title": "Spring Boot Microservices Architecture",
    "content": "Designing resilient microservices using Outbox pattern...",
    "tags": ["spring", "microservices"],
    "metadata": {
      "author": "John Doe",
      "department": "Engineering"
    }
  }
  ```
- **Response** (201 Created):
  ```json
  {
    "id": "648a7b3b9b4f2c7104b281f6",
    "tenantId": "tenant1",
    "title": "Spring Boot Microservices Architecture",
    "content": "Designing resilient microservices using Outbox pattern...",
    "tags": ["spring", "microservices"],
    "metadata": {
      "author": "John Doe",
      "department": "Engineering"
    },
    "createdAt": "2026-07-15T14:32:00.123",
    "updatedAt": "2026-07-15T14:32:00.123"
  }
  ```

### B. Search Documents
`GET /search?q=spring&page=0&size=10`
- **Headers**: `X-Tenant-ID: tenant1`
- **Response** (200 OK):
  ```json
  {
    "hits": [
      {
        "id": "648a7b3b9b4f2c7104b281f6",
        "tenantId": "tenant1",
        "title": "Spring Boot Microservices Architecture",
        "content": "Designing resilient microservices using Outbox pattern...",
        "tags": ["spring", "microservices"],
        "score": 1.285,
        "highlights": {
          "title": ["<em>Spring</em> Boot Microservices Architecture"]
        }
      }
    ],
    "totalHits": 1,
    "page": 0,
    "size": 10,
    "tagFacets": {
      "spring": 1,
      "microservices": 1
    },
    "fallback": false
  }
  ```

### C. Retrieve Document
`GET /documents/{id}`
- **Headers**: `X-Tenant-ID: tenant1`
- **Response** (200 OK): Same model as `POST /documents`.

### D. Delete Document
`DELETE /documents/{id}`
- **Headers**: `X-Tenant-ID: tenant1`
- **Response**: `204 No Content` (Soft-deletes from MongoDB, triggers asynchronous ES deletion).

---

## 5. Consistency & Replication Model

The system operates on an **eventually consistent** model:
- **Write Path**: Immediately consistent and durable in MongoDB.
- **Read Path**: Eventually consistent. The change stream propagation delay + RabbitMQ ingestion time + Elasticsearch refresh interval (~1s) introduce a minor replication lag (usually <1.1s total under normal conditions).
- **Trade-off**: Provides ultra-low write latency (~10-20ms) and prevents search index bottlenecks from slowing down client writes.
