package com.search.service.controller;

import com.search.service.context.TenantContext;
import com.search.service.controller.model.SearchApiResponse;
import com.search.service.service.SearchService;
import com.search.service.service.bo.LayerMapper;
import com.search.service.service.bo.SearchResultBO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for full-text document search.
 * Interacts with SearchApiResponse model and delegates to SearchService.
 */
@Slf4j
@RestController
@RequestMapping("/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;

    /**
     * GET /search?q={query}&tenant={tenantId}&page=0&size=10
     *
     * Query params:
     *   q      — full-text search query (required)
     *   page   — zero-based page index (default: 0)
     *   size   — page size (default: 10, max recommended: 100)
     */
    @GetMapping
    public ResponseEntity<SearchApiResponse> search(
            @RequestParam String q,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size) {

        String tenantId = TenantContext.getTenantId();
        log.debug("Search request: tenant={} query='{}' page={} size={}", tenantId, q, page, size);

        SearchResultBO searchResultBO = searchService.search(tenantId, q, page, size);
        SearchApiResponse response = LayerMapper.toResponse(searchResultBO);

        return ResponseEntity.ok(response);
    }
}
