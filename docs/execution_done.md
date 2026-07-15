# Execution Done: Log of Completed Refactoring and Features

This file keeps track of all actions and implementations completed so far for traceability.

## Completed Iterations

### 1. Clean Layered Architecture Refactoring (Controller → Service → Repository)
- **API Models (`controller/model/`)**: Created custom models exposed outside the system:
  - `DocumentApiRequest`
  - `DocumentApiResponse`
  - `SearchHitApiResult`
  - `SearchApiResponse`
- **Business Objects (`service/bo/`)**: Created service-layer domain objects:
  - `DocumentBO`
  - `SearchHitBO`
  - `SearchResultBO`
- **Layer Mapper (`service/bo/LayerMapper.java`)**: Designed a mapper inside the business package to isolate data transformations between layers.
- **Repository Entities (`repository/dto/`)**: Created entities mapped 1-to-1 with database schemas:
  - `DocumentEntity` (MongoDB)
  - `ESDocumentEntity` (Elasticsearch)
  - `OutboxEventEntity` (MongoDB Outbox)
  - `ESSearchHit` (ES search results container)
  - `ESSearchResult` (ES search results aggregator)
- **MongoRepository (`repository/MongoRepository.java`)**: Created a dedicated Mongo handler to wrap all MongoDB query logic and separate it from services.
- **ESRepository (`repository/ESRepository.java`)**: Created a dedicated Elasticsearch repository encapsulating ES client index/delete calls and search query building.
- **Service/Controller Refactoring**:
  - `DocumentService` & `SearchService` refactored to consume and return BOs only.
  - `DocumentController` & `SearchController` refactored to perform mappings to API responses.
  - `OutboxScheduler` and `IndexingConsumer` refactored to work with new entity classes.
- **Cleanup**: Renamed all original models to `_bkp` first. Once the build compiled and tests passed successfully, deleted those backup files.

### 2. Elasticsearch Index Settings & Analyzer Mapping
- **Settings (`settings.json`)**: Configured customized `ngram` tokenizer (min 3, max 10) and `edge_ngram` tokenizer (min 2, max 15) for prefix/autocomplete analysis.
- **Mappings (`mappings.json`)**:
  - Linked `edge_ngram_analyzer` to the `title` field for instant search-as-you-type.
  - Configured `title.ngram` subfield and `content` field to use `ngram_analyzer` for middle-of-word partial matches.
  - Ensured routing is required on `tenantId` for multi-tenant shard sorting.
- **Startup Auto-Creation (`ElasticsearchIndexInitializer.java`)**: Created a bean that checks if the `documents` index exists on startup, loads settings/mappings from resources, and builds the index automatically.
- **Documentation (`document/elasticsearch_index_setup.md`)**: Documented the index structure and manual cURL/API setup procedures.

### 3. Observability — Metrics Configuration
- **Settings Gauge (`MetricsConfig.java`)**: Registered a custom Gauge `es.circuit.breaker.state` linked to the Resilience4j `elasticsearch` Circuit Breaker state (mapping CLOSED=0, HALF_OPEN=1, OPEN=2).
- **Rejection Tracking (`RateLimitFilter.java`)**: Injected `MeterRegistry` and incremented the counter `rate.limit.rejections` (tagged by `tenantId`) when requests are dropped due to rate exhaustion.
- **Latency Monitoring (`SearchService.java`)**: Integrated timing logic around search operations using the `search.latency` Timer (tagged by `tenantId`).
- **Index Count Monitoring (`ESRepository.java`)**: Monitored index operations count using the `document.index.count` Counter (tagged by `tenantId`).

### 4. Submission Artifacts & Documentation
- **Architecture Design Document (`architecture.md`)**: Produced an architectural diagram and description covering write paths, read paths, API contracts, and consistency trade-offs.
- **Production Readiness Analysis (`production-readiness.md`)**: Evaluated operational preparedness: scaling, failovers, TLS security, trace tracking, and SLA targets.
- **Updated README (`README.md`)**: Authored a detailed setup guide covering Docker Compose, local environments, API endpoints, and dashboards.
- **Postman Collection (`postman_collection.json`)**: Created a pre-configured JSON collection covering index, search, read, delete, and health-check endpoints.

### 5. Unified Project Documentation
- **Consolidated Overview (`project.md`)**: Created a root-level documentation file summarizing the system overview, setup guidelines, Mermaid flow diagrams, Principle Engineer showcase details, and AI co-development notes.
- **Folder Restructuring**: Re-organized all instruction files under `docs/temp/` and documentation specifications under the unified `docs/` folder, correcting all internal file linkages.
