package com.search.service.controller.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response payload for a single document retrieval or creation.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DocumentApiResponse {

    private String id;
    private String tenantId;
    private String title;
    private String content;
    private List<String> tags;
    private Map<String, Object> metadata;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
