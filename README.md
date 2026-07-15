# Distributed Document Search Service

A multi-tenant, horizontally scalable, and resilient distributed document search service built with Spring Boot.

The service decouples the high-volume write path (durability) from the low-latency read path (search) using the **Transactional Outbox Pattern**, **RabbitMQ**, and an **eventually-consistent Elasticsearch indexing pipeline**.

---

## 1. Prerequisites

- **Java 17**
- **Maven 3.8+**
- **Docker & Docker Compose**

---

## 2. Infrastructure Services

The service coordinates the following infrastructure containers via Docker Compose:
- **Elasticsearch (v8.13.0)**: Low-latency full-text search with tenant routing.
- **MongoDB (v7.0)**: Source-of-truth datastore.
- **Redis (v7)**: Distributed caching for search queries and per-tenant rate-limiting token buckets.
- **RabbitMQ (v3.13)**: Message broker ensuring at-least-once document sync propagation.
- **Zipkin (v3)**: Distributed tracing server capturing span scopes across requests.
- **Kibana (v8.13.0)**: Visualization UI for Elasticsearch.

---

## 3. Quick Start (Running via Docker Compose)

To launch the complete infrastructure stack along with the Spring Boot application container, run:

```bash
# Build the application jar file
mvn clean package -DskipTests

# Start all services
docker-compose up --build -d
```

### Access Ports & Dashboards:
- **Spring Boot App API**: `http://localhost:8080`
- **RabbitMQ Management Console**: `http://localhost:15672` (Username: `guest`, Password: `guest`)
- **Zipkin Dashboard**: `http://localhost:9411`
- **Kibana Dashboard**: `http://localhost:5601`
- **Elasticsearch Engine**: `http://localhost:9200`
- **MongoDB Instance**: `mongodb://localhost:27017`

---

## 4. API Endpoints Reference

All requests must pass a tenant context:
- Write APIs (`POST`, `DELETE`) require the **`X-Tenant-ID`** HTTP header.
- Read APIs (`GET`) can use **either** the `X-Tenant-ID` header or the **`tenant`** query parameter.

### 1. Index Document
- **Endpoint**: `POST /documents`
- **Headers**: `X-Tenant-ID: tenant_abc`
- **Payload**:
  ```json
  {
    "title": "Spring Boot Clean Architecture",
    "content": "A detailed layout of controller, service and repository layers...",
    "tags": ["spring-boot", "architecture"],
    "metadata": {
      "author": "Jane Doe"
    }
  }
  ```

### 2. Search Documents (Fuzzy, Highlighted, Faceted)
- **Endpoint**: `GET /search?q=architecture&page=0&size=10&tenant=tenant_abc`
- **Response**: Returns matching documents with search scores, highlighted matching terms (wrapped in `<em>` tags), and faceted count distributions on `tags`.

### 3. Retrieve Document
- **Endpoint**: `GET /documents/{id}`
- **Headers**: `X-Tenant-ID: tenant_abc`

### 4. Delete Document
- **Endpoint**: `DELETE /documents/{id}`
- **Headers**: `X-Tenant-ID: tenant_abc`

### 5. Health Check Components
- **Endpoint**: `GET /actuator/health`
- **Response**: Exposes individual component status details for MongoDB, Redis, RabbitMQ, and Elasticsearch.

---

## 5. Local Development (Running App Locally)

To run the application locally while pointing to dockerized services:

1. Spin up only the backing databases:
   ```bash
   docker-compose up -d elasticsearch mongodb redis rabbitmq zipkin
   ```
2. Run the Spring Boot application using Maven:
   ```bash
   mvn spring-boot:run
   ```

---

## 6. Project Architecture Docs

Detailed designs, storage choices, and production operational strategies are available in the workspace:
- **System Architecture**: [architecture.md](file:///d:/Work/java-code/java-code/docs/architecture.md)
- **Production Readiness Analysis**: [production-readiness.md](file:///d:/Work/java-code/java-code/docs/production-readiness.md)
- **Elasticsearch Index & Analyzer Setup**: [elasticsearch_index_setup.md](file:///d:/Work/java-code/java-code/docs/elasticsearch_index_setup.md)
- **Completed Execution Log**: [execution_done.md](file:///d:/Work/java-code/java-code/docs/execution_done.md)
