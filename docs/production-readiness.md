# Production Readiness Analysis: Distributed Document Search Service

This document provides a production readiness evaluation of the service, highlighting scalability, resilience, security, observability, performance, operations, and SLA guarantees.

---

## 1. Scalability

### App Service Layer
- **Horizontal Scaling**: Stateless Spring Boot instances can be scaled behind an API Gateway (e.g. Spring Cloud Gateway, NGINX).
- **Stateless Session** ✅: Rate limiter state is backed by Redis via `LettuceBasedProxyManager` (Bucket4j). Per-tenant token buckets are stored in Redis under `rate_limit:<tenantId>` keys — quota is globally enforced across all pods; no JVM-local state survives pod restarts or is duplicated across replicas.

### Database Layers (MongoDB)
- **Sharded Architecture**: In production, MongoDB operates as a sharded cluster with multiple config servers, a replica set per shard, and `mongos` query routers.
- **Shard Keys**: Using `{ tenantId: 1, _id: 1 }` as the shard key ensures optimal data distribution and localized single-shard queries.

### Search Engine (Elasticsearch)
- **Shard Allocation**: Primary shards are set to 5 with 1 replica by default, allowing scaling across 5 index nodes. Larger deployments should scale shards based on capacity planning (e.g. keeping shard size under 30GB).

---

## 2. Resilience & Disaster Recovery

- **Circuit Breakers**: `Resilience4j` protects the application from slow/hanging Elasticsearch nodes. On trip, the app falls back to MongoDB full-text search.
- **Dead Letter Queue (DLQ)**: RabbitMQ listener failures route unprocessed indexing tasks to `document-dlq`. Alerts must be configured on DLQ size to alert operators.
- **RabbitMQ HA**: Queues must be configured as Quorum Queues to ensure message replicas survive broker failure.

---

## 3. Security

- **Tenant Isolation**: Logically isolated at the query layer via mandatory filter on `tenantId`.
- **Authentication**: JWT token verification at the gateway level. The `tenantId` claim must be extracted from the token and injected as the `X-Tenant-ID` header.
- **Encryption in Transit**: TLS 1.3 enforced for all internal traffic (App -> Mongo, App -> Redis, App -> ES).
- **Encryption at Rest**:
  - MongoDB field-level encryption for sensitive metadata.
  - Elasticsearch encrypted volumes (dm-crypt/LUKS).

---

## 4. Observability

- **Metrics Collection**: Custom Prometheus metrics (e.g. `es.circuit.breaker.state`, `search.latency`, `rate.limit.rejections`) are scraped from `/actuator/prometheus`.
- **Log Aggregation**: Structured JSON logs are forwarded to ELK/Grafana Loki. MDC tags (`traceId`, `tenantId`) allow cross-tenant query tracing.
- **Distributed Tracing**: brave/zipkin propagation traces request hops from HTTP clients through RabbitMQ brokers to downstream components.

---

## 5. Performance Optimizations

- **Edge N-gram Autocomplete**: Avoids heavy regex search queries by indexing prefix tokens, yielding low search latency.
- **Caching**: L2 Redis caching:
  - Cache search queries (5 min TTL) to avoid hitting Elasticsearch for duplicate search requests.
  - Cache document detail lookups (30 min TTL) to offload MongoDB reads.
- **Bulk Indexing**: For high-write ingest pipelines, adapt `IndexingConsumer` to use bulk Elasticsearch helper APIs rather than indexing document-by-document.

---

## 6. Operations & Maintenance

- **Deployments**: Can achieve zero-downtime rolling updates (blue-green or canary) since all services are stateless.
- **Backup & Restore**:
  - Daily MongoDB snapshots.
  - Elasticsearch snapshots configured using repository-s3 plugins.
- **Index Re-indexing**: Use Elasticsearch `_reindex` API with aliases to update settings/analyzers without search downtime.

---

## 7. Service Level Agreement (SLA) Target: 99.95%

Achieving the high-availability target is supported by:
- Multi-AZ deployments of the application, MongoDB, RabbitMQ, and Elasticsearch.
- Per-tenant rate limiting to prevent noisy-neighbor workloads from exhausting system resources.
- Fallback FTS to MongoDB, ensuring search queries degrade gracefully rather than failing completely.
