package com.search.service.service.bo;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Internal business object representing a single search hit.
 */
@Data
@Builder
public class SearchHitBO {
    private String id;
    private String tenantId;
    private String title;
    private String content;
    private List<String> tags;
    private Double score;
    private Map<String, List<String>> highlights;
}
