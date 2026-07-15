package com.search.service.service;

import com.search.service.repository.ESRepository;
import com.search.service.repository.MongoRepository;
import com.search.service.repository.dto.DocumentEntity;
import com.search.service.repository.dto.ESSearchResult;
import com.search.service.service.bo.LayerMapper;
import com.search.service.service.bo.SearchHitBO;
import com.search.service.service.bo.SearchResultBO;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Full-text search service with three layers:
 *
 *   Layer 1 — Redis cache: eliminates repeated identical queries (5 min TTL)
 *   Layer 2 — Elasticsearch: primary low-latency, feature-rich search engine
 *   Layer 3 — MongoDB fallback: activated when the ES circuit breaker opens
 *
 * This class delegates all database-specific query logic to ESRepository and MongoRepository.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SearchService {

    private final ESRepository esRepository;
    private final MongoRepository mongoRepository;
    private final MeterRegistry meterRegistry;

    @Cacheable(value = "searches",
               key   = "#tenantId + ':' + #query + ':' + #page + ':' + #size")
    @CircuitBreaker(name = "elasticsearch", fallbackMethod = "searchInMongoDB")
    public SearchResultBO search(String tenantId, String query, int page, int size) {
        log.debug("Executing search in Elasticsearch: tenant={}, query='{}', page={}, size={}", 
                tenantId, query, page, size);
        long startTime = System.nanoTime();
        try {
            ESSearchResult esResult = esRepository.search(tenantId, query, page, size);
            return LayerMapper.toBO(esResult, false);
        } finally {
            long duration = System.nanoTime() - startTime;
            meterRegistry.timer("search.latency", "tenantId", tenantId)
                    .record(Duration.ofNanos(duration));
        }
    }

    /**
     * MongoDB fallback executed when the Elasticsearch circuit breaker is open.
     */
    public SearchResultBO searchInMongoDB(
            String tenantId, String query, int page, int size, Throwable cause) {
        log.warn("Circuit breaker OPEN — falling back to MongoDB prefix search. tenant={} cause={}",
                tenantId, cause.getMessage());

        List<DocumentEntity> docs = mongoRepository.fallbackSearch(
                query, tenantId, PageRequest.of(page, size));

        List<SearchHitBO> hits = docs.stream()
                .map(LayerMapper::toSearchHitBO)
                .collect(Collectors.toList());

        return SearchResultBO.builder()
                .hits(hits)
                .totalHits(hits.size())
                .page(page)
                .size(size)
                .fallback(true)
                .build();
    }
}
