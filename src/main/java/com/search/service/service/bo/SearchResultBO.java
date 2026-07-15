package com.search.service.service.bo;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Internal business object representing search results.
 */
@Data
@Builder
public class SearchResultBO {
    private List<SearchHitBO> hits;
    private long totalHits;
    private int page;
    private int size;
    private Map<String, Long> tagFacets;
    private boolean fallback;
}
