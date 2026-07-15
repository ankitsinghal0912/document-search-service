package com.search.service.controller.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Wrapper for a single search result hit exposed by controller.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SearchHitApiResult {

    private String id;
    private String tenantId;
    private String title;
    private String content;
    private List<String> tags;

    /** Relevance score assigned by Elasticsearch. */
    private Double score;

    /**
     * Highlighted fragments. Keys are field names ("title", "content");
     * values are snippet strings with matched terms wrapped in {@code <em>} tags.
     */
    private Map<String, List<String>> highlights;
}
