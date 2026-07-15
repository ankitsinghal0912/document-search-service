package com.search.service.web;

import com.search.service.context.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.UUID;

/**
 * Extracts tenant identity from every incoming HTTP request.
 *
 * Resolution order:
 *  1. HTTP header  : X-Tenant-ID   (used by write APIs: POST, DELETE)
 *  2. Query param  : tenant         (used by read API:  GET /search?tenant=...)
 *
 * Rejects requests missing a tenant identifier with HTTP 400.
 * Injects tenantId and a unique requestId into MDC for structured logging.
 */
@Slf4j
@Component
public class TenantInterceptor implements HandlerInterceptor {

    private static final String HEADER_TENANT    = "X-Tenant-ID";
    private static final String PARAM_TENANT     = "tenant";
    private static final String MDC_TENANT       = "tenantId";
    private static final String MDC_REQUEST_ID   = "requestId";

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) throws Exception {

        String tenantId = request.getHeader(HEADER_TENANT);
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = request.getParameter(PARAM_TENANT);
        }

        if (tenantId == null || tenantId.isBlank()) {
            log.warn("Request rejected: missing tenant identifier. URI={}", request.getRequestURI());
            response.sendError(HttpServletResponse.SC_BAD_REQUEST,
                    "Missing required tenant identifier. Provide X-Tenant-ID header or 'tenant' query param.");
            return false;
        }

        TenantContext.setTenantId(tenantId);

        // Inject into MDC so every log line emitted during this request
        // automatically carries tenant and request correlation IDs.
        MDC.put(MDC_TENANT, tenantId);
        MDC.put(MDC_REQUEST_ID, UUID.randomUUID().toString());

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        TenantContext.clear();
        MDC.remove(MDC_TENANT);
        MDC.remove(MDC_REQUEST_ID);
    }
}
