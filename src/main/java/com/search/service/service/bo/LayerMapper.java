package com.search.service.service.bo;

import com.search.service.controller.model.DocumentApiRequest;
import com.search.service.controller.model.DocumentApiResponse;
import com.search.service.controller.model.SearchApiResponse;
import com.search.service.controller.model.SearchHitApiResult;
import com.search.service.repository.dto.DocumentEntity;
import com.search.service.repository.dto.ESDocumentEntity;
import com.search.service.repository.dto.ESSearchHit;
import com.search.service.repository.dto.ESSearchResult;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Dedicated mapper present in the business package to convert between:
 * - Repository DTO/Entities <-> Business Objects (BO)
 * - Business Objects (BO) <-> Controller API Models
 */
public class LayerMapper {

    // --- Controller Model <-> BO ---

    public static DocumentBO toBO(DocumentApiRequest request) {
        if (request == null) return null;
        return DocumentBO.builder()
                .title(request.getTitle())
                .content(request.getContent())
                .tags(request.getTags())
                .metadata(request.getMetadata())
                .build();
    }

    public static DocumentApiResponse toResponse(DocumentBO bo) {
        if (bo == null) return null;
        return DocumentApiResponse.builder()
                .id(bo.getId())
                .tenantId(bo.getTenantId())
                .title(bo.getTitle())
                .content(bo.getContent())
                .tags(bo.getTags())
                .metadata(bo.getMetadata())
                .createdAt(bo.getCreatedAt())
                .updatedAt(bo.getUpdatedAt())
                .build();
    }

    public static SearchApiResponse toResponse(SearchResultBO bo) {
        if (bo == null) return null;
        List<SearchHitApiResult> apiHits = bo.getHits() == null ? Collections.emptyList() :
                bo.getHits().stream()
                        .map(LayerMapper::toResponse)
                        .collect(Collectors.toList());

        return SearchApiResponse.builder()
                .hits(apiHits)
                .totalHits(bo.getTotalHits())
                .page(bo.getPage())
                .size(bo.getSize())
                .tagFacets(bo.getTagFacets())
                .fallback(bo.isFallback())
                .build();
    }

    public static SearchHitApiResult toResponse(SearchHitBO bo) {
        if (bo == null) return null;
        return SearchHitApiResult.builder()
                .id(bo.getId())
                .tenantId(bo.getTenantId())
                .title(bo.getTitle())
                .content(bo.getContent())
                .tags(bo.getTags())
                .score(bo.getScore())
                .highlights(bo.getHighlights())
                .build();
    }

    // --- BO <-> Repository Entity/DTO ---

    public static DocumentEntity toEntity(DocumentBO bo) {
        if (bo == null) return null;
        return DocumentEntity.builder()
                .id(bo.getId())
                .tenantId(bo.getTenantId())
                .title(bo.getTitle())
                .content(bo.getContent())
                .tags(bo.getTags())
                .metadata(bo.getMetadata())
                .createdAt(bo.getCreatedAt())
                .updatedAt(bo.getUpdatedAt())
                .build();
    }

    public static DocumentBO toBO(DocumentEntity entity) {
        if (entity == null) return null;
        return DocumentBO.builder()
                .id(entity.getId())
                .tenantId(entity.getTenantId())
                .title(entity.getTitle())
                .content(entity.getContent())
                .tags(entity.getTags())
                .metadata(entity.getMetadata())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public static ESDocumentEntity toESEntity(DocumentBO bo) {
        if (bo == null) return null;
        return ESDocumentEntity.builder()
                .id(bo.getId())
                .tenantId(bo.getTenantId())
                .title(bo.getTitle())
                .content(bo.getContent())
                .tags(bo.getTags())
                .createdAt(bo.getCreatedAt())
                .updatedAt(bo.getUpdatedAt())
                .build();
    }

    public static ESDocumentEntity toESEntity(DocumentEntity entity) {
        if (entity == null) return null;
        return ESDocumentEntity.builder()
                .id(entity.getId())
                .tenantId(entity.getTenantId())
                .title(entity.getTitle())
                .content(entity.getContent())
                .tags(entity.getTags())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public static SearchResultBO toBO(ESSearchResult result, boolean fallback) {
        if (result == null) return null;
        List<SearchHitBO> boHits = result.getHits() == null ? Collections.emptyList() :
                result.getHits().stream()
                        .map(LayerMapper::toBO)
                        .collect(Collectors.toList());

        return SearchResultBO.builder()
                .hits(boHits)
                .totalHits(result.getTotalHits())
                .page(result.getPage())
                .size(result.getSize())
                .tagFacets(result.getTagFacets())
                .fallback(fallback)
                .build();
    }

    public static SearchHitBO toBO(ESSearchHit hit) {
        if (hit == null) return null;
        ESDocumentEntity doc = hit.getDocument();
        if (doc == null) {
            return SearchHitBO.builder().id(hit.getId()).score(hit.getScore()).build();
        }
        return SearchHitBO.builder()
                .id(hit.getId())
                .tenantId(doc.getTenantId())
                .title(doc.getTitle())
                .content(doc.getContent())
                .tags(doc.getTags())
                .score(hit.getScore())
                .highlights(hit.getHighlights())
                .build();
    }

    public static SearchHitBO toSearchHitBO(DocumentEntity doc) {
        if (doc == null) return null;
        return SearchHitBO.builder()
                .id(doc.getId())
                .tenantId(doc.getTenantId())
                .title(doc.getTitle())
                .content(doc.getContent())
                .tags(doc.getTags())
                .build();
    }
}
