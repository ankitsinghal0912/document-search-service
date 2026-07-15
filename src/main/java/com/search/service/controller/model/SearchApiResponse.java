package com.search.service.controller.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Top-level search response exposed by controller.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SearchApiResponse {

    private List<SearchHitApiResult> hits;
    private long totalHits;
    private int page;
    private int size;

    /** Faceted aggregation counts for the "tags" field. Key=tag, Value=count. */
    private Map<String, Long> tagFacets;

    /**
     * True if the response was served from MongoDB (Elasticsearch unavailable).
     * Clients can display a "degraded mode" indicator.
     */
    @Builder.Default
    private boolean fallback = false;
}
