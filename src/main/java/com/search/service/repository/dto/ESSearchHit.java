package com.search.service.repository.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Repository DTO representing a single hit from an Elasticsearch search.
 */
@Data
@Builder
public class ESSearchHit {
    private String id;
    private ESDocumentEntity document;
    private Double score;
    private Map<String, List<String>> highlights;
}
