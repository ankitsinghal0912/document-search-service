package com.search.service.controller;

import com.search.service.context.TenantContext;
import com.search.service.controller.model.DocumentApiRequest;
import com.search.service.controller.model.DocumentApiResponse;
import com.search.service.service.DocumentService;
import com.search.service.service.bo.DocumentBO;
import com.search.service.service.bo.LayerMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for document lifecycle operations.
 * Interacts with DocumentApiRequest/DocumentApiResponse models and delegates to DocumentService.
 */
@Slf4j
@RestController
@RequestMapping("/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    /**
     * POST /documents
     *
     * Headers: X-Tenant-ID: {tenantId}
     * Body: { "title": "...", "content": "...", "tags": [...], "metadata": {...} }
     *
     * Returns: 201 Created with the persisted document
     */
    @PostMapping
    public ResponseEntity<DocumentApiResponse> createDocument(
            @RequestBody @Valid DocumentApiRequest request) {

        log.debug("Received create document request");
        DocumentBO inputBO = LayerMapper.toBO(request);
        DocumentBO savedBO = documentService.createDocument(inputBO);
        DocumentApiResponse response = LayerMapper.toResponse(savedBO);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * GET /documents/{id}
     *
     * Headers: X-Tenant-ID: {tenantId}
     *
     * Returns: 200 OK with document details, or 404 Not Found.
     */
    @GetMapping("/{id}")
    public ResponseEntity<DocumentApiResponse> getDocument(@PathVariable String id) {
        String tenantId = TenantContext.getTenantId();
        log.debug("Received get document request: id={}, tenant={}", id, tenantId);

        return documentService.getDocument(id, tenantId)
                .map(LayerMapper::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * DELETE /documents/{id}
     *
     * Headers: X-Tenant-ID: {tenantId}
     *
     * Performs a soft delete (captured asynchronously by the CDC change stream).
     * Returns: 204 No Content.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteDocument(@PathVariable String id) {
        log.debug("Received delete document request: id={}", id);
        documentService.deleteDocument(id);
        return ResponseEntity.noContent().build();
    }
}
