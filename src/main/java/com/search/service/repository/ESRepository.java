package com.search.service.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsBucket;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.search.service.repository.dto.ESDocumentEntity;
import com.search.service.repository.dto.ESSearchHit;
import com.search.service.repository.dto.ESSearchResult;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Dedicated Repository for Elasticsearch operations, separating query building
 * and index management from the Service layer and Messaging consumer.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class ESRepository {

    private final ElasticsearchClient esClient;
    private final MeterRegistry meterRegistry;

    /**
     * Search Elasticsearch for documents matching query.
     */
    public ESSearchResult search(String tenantId, String query, int page, int size) {
        try {
            SearchRequest request = SearchRequest.of(r -> r
                    .index("documents")
                    .routing(tenantId)
                    .query(q -> q.bool(b -> b
                            .must(m -> m.multiMatch(mm -> mm
                                    .fields("title^3", "content^1")
                                    .query(query)
                                    .fuzziness("AUTO")
                                    .type(TextQueryType.BestFields)
                            ))
                            .filter(f -> f.term(t -> t
                                    .field("tenantId")
                                    .value(tenantId)
                            ))
                    ))
                    .from(page * size)
                    .size(size)
                    .highlight(h -> h
                            .fields("title",   hf -> hf.numberOfFragments(1))
                            .fields("content", hf -> hf.numberOfFragments(2))
                    )
                    .aggregations("tag_facets", a -> a
                            .terms(t -> t.field("tags").size(20))
                    )
            );

            co.elastic.clients.elasticsearch.core.SearchResponse<ESDocumentEntity> esResponse =
                    esClient.search(request, ESDocumentEntity.class);

            List<ESSearchHit> hits = esResponse.hits().hits().stream()
                    .map(this::mapHit)
                    .collect(Collectors.toList());

            long total = esResponse.hits().total() != null
                    ? esResponse.hits().total().value() : 0;

            return ESSearchResult.builder()
                    .hits(hits)
                    .totalHits(total)
                    .page(page)
                    .size(size)
                    .tagFacets(extractFacets(esResponse))
                    .build();

        } catch (Exception e) {
            log.error("Elasticsearch search error", e);
            throw new RuntimeException("Elasticsearch unavailable", e);
        }
    }

    /**
     * Index a document in Elasticsearch.
     */
    public void indexDocument(ESDocumentEntity doc, String tenantId) throws Exception {
        esClient.index(i -> i
                .index("documents")
                .routing(tenantId)
                .id(doc.getId())
                .document(doc)
        );
        // Record document index count metric in Micrometer
        meterRegistry.counter("document.index.count", "tenantId", tenantId).increment();

        log.info("Indexed document id={} tenant={}", doc.getId(), tenantId);
    }

    /**
     * Delete a document from Elasticsearch.
     */
    public void deleteDocument(String docId, String tenantId) throws Exception {
        try {
            esClient.delete(d -> d
                    .index("documents")
                    .routing(tenantId)
                    .id(docId)
            );
            log.info("Deleted ES document id={} tenant={}", docId, tenantId);
        } catch (co.elastic.clients.elasticsearch._types.ElasticsearchException e) {
            if (e.status() == 404) {
                log.warn("ES document not found during delete (noop): id={}", docId);
            } else {
                throw e;
            }
        }
    }

    private ESSearchHit mapHit(Hit<ESDocumentEntity> hit) {
        ESDocumentEntity doc = hit.source();
        if (doc == null) {
            return ESSearchHit.builder().id(hit.id()).build();
        }

        Map<String, List<String>> highlights = hit.highlight().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        return ESSearchHit.builder()
                .id(hit.id())
                .document(doc)
                .score(hit.score())
                .highlights(highlights.isEmpty() ? null : highlights)
                .build();
    }

    private Map<String, Long> extractFacets(
            co.elastic.clients.elasticsearch.core.SearchResponse<ESDocumentEntity> response) {
        try {
            var agg = response.aggregations().get("tag_facets");
            if (agg == null || !agg.isSterms()) return Collections.emptyMap();
            return agg.sterms().buckets().array().stream()
                    .collect(Collectors.toMap(
                            b -> b.key().stringValue(),
                            StringTermsBucket::docCount
                    ));
        } catch (Exception e) {
            log.warn("Could not extract tag facets: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }
}
