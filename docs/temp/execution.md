# Project Execution Plan: Distributed Document Search Service

This document details the step-by-step implementation plan for the Distributed Document Search Service. The system is designed for high volume (10M+ documents), low latency (<500ms p95), and multi-tenant isolation.

## Phase 1: Environment Setup & Configuration
1. **Docker Compose Setup**: Create a `docker-compose.yml` defining services:
   - **Elasticsearch (v8.x)**: Configure with a multi-shard template (e.g., 5 primary shards, 1 replica) for horizontal scaling.
   - **MongoDB**: Configure with sharding enabled, defining shard keys to distribute data across multiple simulated shard nodes.
   - **Redis** for caching search queries & rate limiting.
   - **RabbitMQ** as the asynchronous message broker.
   - **Zipkin** for distributed trace collection.
2. **Dependencies (`pom.xml`)**: Add Spring Boot starters:
   - Data MongoDB, Data Elasticsearch, Data Redis, AMQP (RabbitMQ), Web, Lombok, Resilience4j, Micrometer, Testcontainers.
3. **Application Configuration (`application.yml`)**: Connection strings, rate limit thresholds, circuit breaker configs, and tracing settings.

## Phase 2: Core Components & Multi-Tenancy
1. **Tenant Context & Filter**:
   - `TenantContext` to store the tenant identifier in a `ThreadLocal`.
   - `TenantInterceptor`: Extract tenant ID from **either** the query parameter `tenant` (to match `GET /search?q={query}&tenant={tenantId}`) or the HTTP header `X-Tenant-ID` (for POST/DELETE APIs).
2. **Per-Tenant Rate Limiter**:
   - Implement `RateLimitFilter` using `Bucket4j` and Redis to enforce rate limits per tenant. Returns `429 Too Many Requests`.

## Phase 3: Primary Storage & Write Pipeline (MongoDB)
1. **Sharded Document Entity**:
   - Create `MongoDocument` with fields: `id`, `tenantId`, `title`, `content`, `tags`, `createdAt`, `updatedAt`.
   - Configure a compound shard key `{ tenantId: 1, id: 1 }` to ensure scalable multi-node distribution.
2. **Transactional Outbox Model**:
   - Create `OutboxEvent` with fields: `id`, `tenantId`, `documentId`, `actionType` (CREATE/UPDATE/DELETE), `payload`, `status`.
3. **Repository Layer**:
   - Standard Mongo repositories. Create indexes on `{ tenantId: 1 }` and text indexes on `{ title: "text", content: "text" }` for search fallback.
4. **Write API (POST /documents & DELETE /documents/{id})**:
   - Save document/mark deleted and write outbox event atomically.

## Phase 4: Async Indexing & Deletion Pipeline (RabbitMQ & Elasticsearch)
1. **Outbox Scheduler**:
   - Scan `PENDING` outbox events, push to RabbitMQ, mark as `PROCESSED`.
2. **RabbitMQ Consumer**:
   - Listen to the replication queue and deserialize indexing and deletion tasks.
3. **Elasticsearch Indexing & Deletion**:
   - Configure ES document routing using the `tenantId` as the routing key (`_routing`) to guarantee same-shard lookup.
   - Execute index updates for `CREATE`/`UPDATE` events and delete queries for `DELETE` events.
4. **Dead Letter Exchange (DLX)**:
   - Configure a DLX so messages that fail repeatedly are routed to a dead-letter queue for manual replay.

## Phase 5: Search & Retrieval (Read Path)
1. **Search REST API (GET /search?q={query}&tenant={tenantId})**:
   - Map requests, extract query and tenant variables.
2. **Caching Strategy (Redis)**:
   - Cache GET `/documents/{id}` hits (long TTL ~30 min). Evict on update/delete.
   - Cache search queries per tenant (short TTL ~5 min).
3. **Advanced Search Features**:
   - **Fuzzy Search**: ES MultiMatch with `fuzziness: AUTO` on `title`(^3) and `content`(^1) fields.
   - **Faceted Search**: ES aggregations on `tags` to return facet counts alongside results.
   - **Result Highlighting**: ES `highlight` API returning matched snippets with `<em>` markers.
4. **Fallback Mechanism**:
   - If Elasticsearch is offline or circuit breaker is OPEN, fall back to MongoDB text index filtered by `tenantId`.

## Phase 6: Resilience & Circuit Breakers
1. **Resilience4j on Elasticsearch**:
   - Wrap all ES client calls in a `CircuitBreaker`. On OPEN state, auto-route to MongoDB fallback.
   - Configure: `slidingWindowSize=10`, `failureRateThreshold=50`, `waitDurationInOpenState=30s`.
2. **Retry on RabbitMQ Publishing**:
   - Wrap publish calls with `Retry` (exponential backoff, max 3 attempts) before writing to DLX.

## Phase 7: Observability — Logging, Metrics & Tracing
1. **Structured Logging**:
   - Logback JSON format. Inject `tenantId`, `requestId`, `traceId` into every log line via MDC.
2. **Metrics (Micrometer + Prometheus)**:
   - Expose `/actuator/prometheus`. Track: `search.latency`, `document.index.count`, `rate.limit.rejections`, `es.circuit.breaker.state`.
3. **Distributed Tracing**:
   - Micrometer Tracing with Brave; propagate `traceId`/`spanId` across HTTP and RabbitMQ message headers. Export to Zipkin.
4. **Health Check Endpoint**:
   - `/actuator/health` with custom `SearchServiceHealthIndicator` checking MongoDB, Elasticsearch, Redis, RabbitMQ.
   - Returns `200` (all healthy) or `503` with per-dependency breakdown.

## Phase 8: Architecture Design Document (`architecture.md`)
Produce `architecture.md` covering:
1. High-level system diagram (Mermaid) with all components and data flows.
2. **Write flow**: Client → REST → MongoDB + Outbox → RabbitMQ → ES Indexer.
3. **Read flow**: Client → Redis → Elasticsearch (routed) → MongoDB fallback.
4. Storage strategy rationale (MongoDB + Elasticsearch + Redis).
5. **API contracts**: Request/response examples for all 4 endpoints.
6. **Consistency model**: Eventually consistent — write durable in MongoDB immediately, ES updated async. Document the replication lag trade-off.
7. Caching strategy (L2 Redis: search TTL 5 min, document TTL 30 min).
8. RabbitMQ rationale vs Kafka.
9. Multi-tenancy isolation strategy (shared ES index + routing key + mandatory `tenantId` filter).

## Phase 9: Production Readiness Analysis (`production-readiness.md`)
1. **Scalability**: Horizontal Spring Boot scaling via load balancer; ES cluster shard expansion; MongoDB replica sets + mongos routers.
2. **Resilience**: Resilience4j circuit breaker + DLX + MongoDB replica failover.
3. **Security**: JWT auth with `tenantId` claim; TLS between all services; Mongo field-level encryption.
4. **Observability**: Prometheus + Grafana; Zipkin tracing; ELK for log aggregation.
5. **Performance**: Custom ES analyzers; bulk indexing; query result caching.
6. **Operations**: Blue-green deployment; zero-downtime rolling updates; daily ES + MongoDB snapshots.
7. **SLA (99.95%)**: Multi-AZ ES cluster + MongoDB replica set; rate limiting prevents cascading failures.

## Phase 10: Submission Artifacts
1. **`README.md`**: Setup guide, `docker-compose up` instructions, env vars, and test execution steps.
2. **`postman_collection.json`**: Pre-built collection covering all 5 endpoints (POST, GET doc, GET search, DELETE, health check) with tenant headers and example payloads.
3. **`architecture.md`**: Full architecture design document.
4. **`production-readiness.md`**: Full production readiness analysis.

---

We will wait for user feedback and approval on this implementation design. Once approved, we will execute the steps sequentially.
