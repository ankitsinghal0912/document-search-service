# Project Documentation: Distributed Document Search Service

This document provides a comprehensive overview of the **Distributed Document Search Service**, including its core architecture, data flows, setup guidelines, and design decisions.

---

## 1. Project Overview & Basic Idea

The **Distributed Document Search Service** is a multi-tenant, horizontally scalable, and fault-tolerant full-text search engine. It is designed to handle **10M+ documents** with sub-second latency (95th percentile `<500ms`) and manage high concurrent traffic (1000+ searches per second).

### Core Architectural Decisions:
- **Write Path (MongoDB & Change Streams CDC)**: MongoDB acts as the durable, write-consistent source of truth. Writes are saved in a single, atomic operation to the primary database.
- **Asynchronous Replication (RabbitMQ CDC)**: A Change Stream listener (`MongoCDCListener`) tails MongoDB's oplog, intercepts mutations, and publishes them immediately to RabbitMQ, which replicates changes to Elasticsearch.
- **Read Path (Elasticsearch & Redis)**: Elasticsearch operates as the high-speed search engine with custom `ngram` and `edge_ngram` analyzers. Repeated lookups and query results are cached in Redis to offload traffic. Redis also serves as the **distributed rate-limiting backend**: per-tenant token buckets are stored under `rate_limit:<tenantId>` keys via `LettuceBasedProxyManager`, ensuring quota enforcement is consistent across all pods.
- **Circuit Breaker Fallback**: If Elasticsearch goes offline, `Resilience4j` trips the circuit breaker and automatically routes queries to a lightweight MongoDB fallback search utilizing an index-backed starts-with regex on the `title` field.

---

## 2. High-Level System Architecture & Flow

### System Topology Diagram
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
    SB -->|3. Fallback: Prefix Search| Mongo
```

### The Ingestion Pipeline (Write Flow)
1. **Client** hits `POST /documents` with the `X-Tenant-ID` header.
2. **Spring Boot App** saves the document inside the MongoDB `documents` collection in a single, atomic operation.
3. **CDC Listener** (`MongoCDCListener`) tails MongoDB's change stream oplog, intercepts the insert/update/delete events, and pushes the event to RabbitMQ.
4. **IndexingConsumer** listens to the RabbitMQ queue, deserializes the document payload, and indexes/deletes it in Elasticsearch.

### The Search Pipeline (Read Flow)
1. **Client** calls `GET /search?q={query}` with the `X-Tenant-ID` header.
2. The request passes the **`RateLimitFilter`**, which checks the tenant's token bucket in Redis.
3. If allowed, `SearchService` checks the **Redis Cache** for duplicate query coordinates.
4. On a cache miss, the service queries **Elasticsearch** using routing by `tenantId` (restricting execution to a single shard).
5. If Elasticsearch is unreachable, the **Resilience4j Circuit Breaker** trips, triggering a fallback search query against MongoDB. To prevent bringing MongoDB down under heavy load, **this fallback search is strictly limited:** it only queries the `title` field for prefix starts-with matches (using the compound index `{ tenantId: 1, title: 1, deleted: 1 }`) and ignores the `content` field.

---

## 3. Getting Started & Setup Guide

### Infrastructure Setup (Docker Compose)
A pre-configured `docker-compose.yml` launches all required databases, queues, and tracing components:

```bash
# Build the Spring Boot application package
mvn clean package -DskipTests

# Start all containers in the background
docker-compose up --build -d
```

### Access Ports & Consoles:
- **Application REST endpoint**: `http://localhost:8080`
- **RabbitMQ Admin Panel**: `http://localhost:15672` (guest/guest)
- **Zipkin distributed traces**: `http://localhost:9411`
- **Elasticsearch API endpoint**: `http://localhost:9200`

### Testing the Endpoints
You can import the pre-configured Postman collection [postman_collection.json](file:///d:/Work/java-code/java-code/postman_collection.json) located in the project root. It includes request bodies, header presets, and configurations for testing all endpoints (`POST`, `GET`, `DELETE`, `/search`, `/actuator/health`).

---

## 4. Architectural Documents Registry

For deeper insights, consult the dedicated markdown files located in the `docs/` folder:
- **System Architecture Document**: [architecture.md](file:///d:/Work/java-code/java-code/docs/architecture.md) (covers API contracts, caching strategy, consistency models, and routing keys).
- **Production Readiness Analysis**: [production-readiness.md](file:///d:/Work/java-code/java-code/docs/production-readiness.md) (describes horizontal scaling, TLS encryption, metrics, zero-downtime updates, and SLA considerations).
- **Elasticsearch Index Setup**: [elasticsearch_index_setup.md](file:///d:/Work/java-code/java-code/docs/elasticsearch_index_setup.md) (contains customized mappings and setting structures for edge_ngram and ngram analyzers).

---

## 5. Principle Engineer Experience Showcase

As a Principle Software Engineer designing this system, several key design choices were made to optimize scalability, resilience, and operational simplicity:

1. **Routing Keys over Index-Per-Tenant**: Creating an Elasticsearch index per tenant is simple but causes "shard explosion" when dealing with thousands of tenants. Using a shared index with `_routing` mapped to `tenantId` guarantees all data for a single tenant is co-located on a single physical shard, enabling low-latency single-shard searches.
2. **Change Data Capture (CDC) over Inline Writes**: Indexing to Elasticsearch directly from the HTTP request thread introduces latency and risk of document loss if the network fails or Elasticsearch is temporarily slow. Capturing database mutations asynchronously via MongoDB Change Streams (CDC) ensures that the write path remains extremely fast, and document changes are replicated eventually consistently to search nodes.
3. **Graceful Fallback**: The Resilience4j circuit breaker prevents cascading failures if Elasticsearch goes offline. The automatic degradation to MongoDB full-text search ensures that client search requests continue to succeed, maintaining service availability.

---

## 6. AI Co-Development & Tooling Note
This system was co-developed using advanced agentic AI coding assistants. AI tools assisted in:
- **Architecture design**: Laying out system components and writing Mermaid sequence and entity flow diagrams.
- **Clean architecture refactoring**: Rearranging models, DTOs, and controllers into strict, decoupled layers.
- **Index analyzer configurations**: Formulating precise JSON mapping settings for prefix (Edge N-gram) and substring (N-gram) analyzers.
- **Integration scripting**: Building standard Postman collections and robust health-check monitors.
