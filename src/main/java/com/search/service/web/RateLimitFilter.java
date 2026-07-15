package com.search.service.web;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-tenant token-bucket rate limiter implemented with Bucket4j.
 *
 * Each tenant gets an independent bucket. Requests that exceed the configured
 * rate return HTTP 429 Too Many Requests with a Retry-After header.
 */
@Slf4j
@Component
public class RateLimitFilter implements Filter {

    private static final String HEADER_TENANT     = "X-Tenant-ID";
    private static final String PARAM_TENANT      = "tenant";

    private final MeterRegistry meterRegistry;

    @Value("${app.rate-limit.capacity:100}")
    private long capacity;

    @Value("${app.rate-limit.refill-tokens:100}")
    private long refillTokens;

    @Value("${app.rate-limit.refill-duration-seconds:60}")
    private long refillDurationSeconds;

    /** In-memory bucket store keyed by tenantId. */
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void doFilter(ServletRequest servletRequest,
                         ServletResponse servletResponse,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest  request  = (HttpServletRequest)  servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        String tenantId = request.getHeader(HEADER_TENANT);
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = request.getParameter(PARAM_TENANT);
        }

        // No tenantId → let TenantInterceptor handle the rejection
        if (tenantId == null || tenantId.isBlank()) {
            chain.doFilter(request, response);
            return;
        }

        Bucket bucket = buckets.computeIfAbsent(tenantId, this::newBucket);

        if (bucket.tryConsume(1)) {
            long remainingTokens = bucket.getAvailableTokens();
            response.setHeader("X-RateLimit-Remaining", String.valueOf(remainingTokens));
            chain.doFilter(request, response);
        } else {
            log.warn("Rate limit exceeded for tenant={}", tenantId);
            // Record rate limit rejection metric in Micrometer
            meterRegistry.counter("rate.limit.rejections", "tenantId", tenantId).increment();

            response.setStatus(429);  // 429 Too Many Requests (SC_TOO_MANY_REQUESTS)
            response.setHeader("Retry-After", String.valueOf(refillDurationSeconds));
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\":\"Rate limit exceeded\",\"retryAfterSeconds\":" + refillDurationSeconds + "}");
        }
    }

    private Bucket newBucket(String tenantId) {
        Bandwidth limit = Bandwidth.classic(
                capacity,
                Refill.intervally(refillTokens, Duration.ofSeconds(refillDurationSeconds)));
        return Bucket.builder().addLimit(limit).build();
    }
}
