# Implementation Plan: Distributed Document Search Service

Design and implement a highly scalable, fault-tolerant, and low-latency Distributed Document Search Service capable of handling millions of documents across multiple tenants. The system will leverage Spring Boot, MongoDB (NoSQL fallback & source of truth), Elasticsearch (search engine), Redis (caching and rate limiting), and RabbitMQ (asynchronous replication message broker).

## High-Level System Architecture

The service operates on a decoupled architecture separating the fast write path (eventually consistent indexing) and the ultra-low-latency read path.

```mermaid
graph TD
    Client[Client Requests] --> Gateway[API Gateway / Rate Limiter]
    Gateway --> SB[Spring Boot App Service]

    %% Write Path
    SB -->|1. Write Document| Mongo[(MongoDB Source of Truth)]
    SB -->|2. Enqueue Index Job| RMQ[[RabbitMQ Queue]]
    RMQ -->|3. Consume & Index| Indexer[Async Indexer Service]
    Indexer -->|4. Bulk Index| ES[Elasticsearch Sharded Cluster]

    %% Read Path
    SB -->|1. Query Cache| Redis[(Redis Cache)]
    Redis -->|Cache Hit| Client
    SB -->|2. Cache Miss: Search| ES
    SB -->|3. Fallback: Retrieve Doc| Mongo
```

---

## Key Design Decisions

> [!IMPORTANT]
> **Tenant Isolation Strategy in Elasticsearch**
> For 10+ million documents and scaling, creating a physical Elasticsearch index per tenant leads to shard explosion (high heap memory consumption). We propose a **Shared Index with Document Routing**:
> - We map documents to a single shared index with a required `tenantId` field.
> - We use `tenantId` as the Elasticsearch **routing key** (`_routing`). This ensures all documents of a single tenant reside on the same shard, keeping search latency low.
> - We enforce a filter query on `tenantId` for every search to guarantee logical isolation.
>
> **Write Path Resiliency (Transactional Outbox Pattern)**
> - Document is saved to MongoDB, and an indexing task is saved to an `Outbox` collection atomically.
> - A background scheduler reads the `Outbox` events, publishes them to RabbitMQ, and marks them as processed.
> - A RabbitMQ listener consumes these events, updates Elasticsearch, and acknowledges. If Elasticsearch is down, RabbitMQ retries with exponential backoff via Resilience4j.

---

## Open Questions / Assumptions

> [!NOTE]
> 1. **Authentication & Identity**: Tenant info is passed via HTTP header `X-Tenant-ID` (write APIs) or query parameter `tenant` (search API). JWT toggle can be added later.
> 2. **Document Format**: Structured JSON documents with `title`, `content`, `tags`, and metadata fields (no binary/PDF parsing in scope).

---

## Proposed Changes

We will restructure the project from a simple console application to a standard Maven-based Spring Boot multi-container project.

### Component Structure

```mermaid
classDiagram
    class DocumentController {
        +createDocument(tenantId, doc)
        +getDocument(tenantId, id)
        +deleteDocument(tenantId, id)
    }
    class SearchController {
        +search(tenantId, query, page, size)
    }
    class DocumentService {
        +saveDocument(tenantId, doc)
        +getDocument(tenantId, id)
        +deleteDocument(tenantId, id)
    }
    class SearchService {
        +search(tenantId, query, page, size)
    }
    class IndexingConsumer {
        +processIndexEvent(event)
    }
    class RateLimitFilter {
        +doFilter(request, response, chain)
    }
    DocumentController --> DocumentService
    SearchController --> SearchService
    DocumentService --> MongoRepository
    DocumentService --> OutboxRepository
    SearchService --> ElasticsearchClient
    SearchService --> RedisTemplate
    IndexingConsumer --> ElasticsearchClient
```

---

### [Component: Build & Config]

#### [NEW] pom.xml
Spring Boot dependencies:
- `spring-boot-starter-web` (REST APIs)
- `spring-boot-starter-data-mongodb` (Primary document store)
- `spring-boot-starter-data-elasticsearch` (High-performance search client)
- `spring-boot-starter-data-redis` (Caching and Rate Limiting)
- `spring-boot-starter-amqp` (RabbitMQ for async processing)
- `spring-boot-starter-actuator` (Health checks & metrics)
- `resilience4j-spring-boot3` (Circuit breakers & retry)
- `micrometer-tracing-bridge-brave` + `zipkin-reporter-brave` (Distributed tracing)
- `bucket4j-core` (Rate limiting token buckets)
- Lombok, Testcontainers

#### [NEW] application.yml
- MongoDB URI and database name.
- Elasticsearch cluster hosts, routing configuration.
- Redis host, port, caching TTLs.
- RabbitMQ host, exchange, queue, DLX bindings.
- Resilience4j circuit breaker and retry configs.
- Micrometer/Zipkin tracing endpoint.
- Tenant rate limiting configurations (e.g. 100 req/min default).

#### [NEW] docker-compose.yml
Services:
- **Elasticsearch** (v8.x, 5 primary shards, 1 replica)
- **MongoDB** (sharding-enabled)
- **Redis** (caching & rate limiting)
- **RabbitMQ** (with management UI)
- **Zipkin** (distributed trace collection)
- **Kibana** (optional ES visualisation)

---

### [Component: Core Logic & Multi-Tenancy]

#### [NEW] TenantContext.java
Thread-local storage for `tenantId` propagated across all downstream layers.

#### [NEW] TenantInterceptor.java
Extracts `tenantId` from query parameter `tenant` (GET /search) or header `X-Tenant-ID` (write APIs). Sets it in `TenantContext` and injects it into MDC for logging.

#### [NEW] RateLimitFilter.java
Servlet filter using Bucket4j + Redis token buckets per tenant. Returns `429 Too Many Requests` when exceeded.

---

### [Component: Data Models & Persistence]

#### [NEW] MongoDocument.java
Entity stored in MongoDB. Compound shard key `{ tenantId: 1, id: 1 }`. Text indexes on `title` and `content` for fallback full-text search.

#### [NEW] ESDocument.java
Elasticsearch document mapping: `title`, `content`, `tags`, `tenantId`. Routing annotation `_routing = tenantId`.

#### [NEW] OutboxEvent.java
Outbox record: `id`, `tenantId`, `documentId`, `actionType` (CREATE/UPDATE/DELETE), `payload`, `status` (PENDING/PROCESSED/FAILED).

---

### [Component: Services & Async Pipeline]

#### [NEW] DocumentService.java
- Saves/deletes document in MongoDB.
- Atomically writes `OutboxEvent` in the same transaction.
- Evicts Redis cache on write/delete.

#### [NEW] SearchService.java
- Checks Redis cache first.
- Constructs ES MultiMatch query with `fuzziness: AUTO`, boost on `title`(^3), aggregations for facets, and `highlight` API.
- Applies `tenantId` routing and mandatory filter.
- Falls back to MongoDB text index if circuit breaker is OPEN.

#### [NEW] OutboxScheduler.java
Scheduled job (500ms) scanning PENDING outbox events → publishes to RabbitMQ → marks PROCESSED.

#### [NEW] IndexingConsumer.java
RabbitMQ listener: handles `CREATE`/`UPDATE` → ES index; `DELETE` → ES delete. Wrapped in Resilience4j Retry.

---

### [Component: Resilience]

#### [NEW] ResilienceConfig.java
- `CircuitBreaker` on all ES client calls: `slidingWindowSize=10`, `failureRateThreshold=50`, `waitDuration=30s`. On OPEN → MongoDB fallback.
- `Retry` on RabbitMQ publish: exponential backoff, max 3 attempts, then DLX.

---

### [Component: Observability]

#### [NEW] Logback JSON Config
Structured logs with `tenantId`, `requestId`, `traceId` injected via MDC.

#### [NEW] MetricsConfig.java
Custom Micrometer metrics: `search.latency`, `document.index.count`, `rate.limit.rejections`, `es.circuit.breaker.state`. Exposed via `/actuator/prometheus`.

#### [NEW] SearchServiceHealthIndicator.java
Custom `HealthIndicator` checking MongoDB, Elasticsearch, Redis, and RabbitMQ. Returns `200` (all up) or `503` with per-dependency detail.

---

## Verification Plan

### Automated Tests
- **Unit Tests**:
  - `RateLimitFilterTest`: Verifies bucket depletion and rejection.
  - `TenantInterceptorTest`: Checks tenant extraction from header and query param.
  - `SearchServiceTest`: Verifies fallback trigger when circuit breaker is OPEN.
- **Integration Tests (Testcontainers)**:
  - Full indexing flow: REST → MongoDB → Outbox → RabbitMQ → Elasticsearch.
  - Caching policies on document update and deletion.
  - ES fallback: shut down ES container, verify queries degrade to MongoDB FTS.

### Manual Verification
Postman Collection / curl script covering:
1. POST /documents (multiple tenants).
2. GET /search?q=...&tenant=... (full-text, fuzzy, faceted, highlighted).
3. GET /documents/{id}.
4. DELETE /documents/{id}.
5. GET /actuator/health.
6. Rate limiter exhaustion (150 req/sec burst).
7. Fallback scenario (ES disabled).
