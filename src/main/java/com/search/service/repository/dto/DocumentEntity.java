package com.search.service.repository.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.TextIndexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Primary document entity stored in MongoDB.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "documents")
@CompoundIndex(name = "idx_tenant_id", def = "{'tenantId': 1, '_id': 1}")
@CompoundIndex(name = "idx_tenant_title_deleted", def = "{'tenantId': 1, 'title': 1, 'deleted': 1}")
public class DocumentEntity {

    @Id
    private String id;

    private String tenantId;

    @TextIndexed(weight = 3)
    private String title;

    @TextIndexed(weight = 1)
    private String content;

    private List<String> tags;

    /** Arbitrary key-value metadata (e.g. author, department, source). */
    private Map<String, Object> metadata;

    /**
     * Soft-delete flag. Documents marked deleted are excluded from search
     * and retrieval but retained for audit / replay purposes.
     */
    @Builder.Default
    private boolean deleted = false;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
