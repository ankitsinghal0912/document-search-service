package com.search.service.controller.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Request payload for creating or updating a document exposed by controller.
 */
@Data
public class DocumentApiRequest {

    @NotBlank(message = "title is required")
    @Size(max = 500, message = "title must be under 500 characters")
    private String title;

    @NotBlank(message = "content is required")
    private String content;

    private List<String> tags;

    /** Arbitrary key-value metadata stored in MongoDB only (not indexed in ES). */
    private Map<String, Object> metadata;
}
