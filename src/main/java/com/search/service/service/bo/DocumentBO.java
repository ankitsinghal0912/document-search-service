package com.search.service.service.bo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Internal business object representing a document.
 */
@Data
@Builder
public class DocumentBO {
    private String id;
    private String tenantId;
    private String title;
    private String content;
    private List<String> tags;
    private Map<String, Object> metadata;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
