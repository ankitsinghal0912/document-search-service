package com.search.service.repository.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Repository DTO representing the aggregated search results from Elasticsearch.
 */
@Data
@Builder
public class ESSearchResult {
    private List<ESSearchHit> hits;
    private long totalHits;
    private int page;
    private int size;
    private Map<String, Long> tagFacets;
}
