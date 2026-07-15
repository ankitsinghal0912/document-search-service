package com.search.service.web;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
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
import java.util.function.Supplier;

/**
 * Per-tenant token-bucket rate limiter backed by Redis via Bucket4j
 * {@link ProxyManager} ({@code LettuceBasedProxyManager}).
 *
 * <p>Unlike the previous in-memory implementation that stored a
 * {@code ConcurrentHashMap<String, Bucket>} in JVM heap, all token-bucket
 * state is kept in Redis under the key {@code rate_limit:<tenantId>}.
 * This means quota enforcement is <em>global</em> across every pod in the
 * cluster — the service is now fully stateless with respect to rate limiting.
 *
 * <p>Requests that exceed the configured rate return HTTP 429 Too Many Requests
 * with {@code Retry-After} and {@code X-RateLimit-Remaining} headers.
 */
@Slf4j
@Component
public class RateLimitFilter implements Filter {

    private static final String HEADER_TENANT = "X-Tenant-ID";
    private static final String PARAM_TENANT  = "tenant";
    private static final String KEY_PREFIX    = "rate_limit:";

    private final MeterRegistry       meterRegistry;
    /** Shared Redis-backed proxy manager; key type matches ProxyManager<String> bean. */
    private final ProxyManager<String> proxyManager;

    @Value("${app.rate-limit.capacity:100}")
    private long capacity;

    @Value("${app.rate-limit.refill-tokens:100}")
    private long refillTokens;

    @Value("${app.rate-limit.refill-duration-seconds:60}")
    private long refillDurationSeconds;

    /**
     * Lazily-initialised bucket configuration supplier.
     * Built once after all {@code @Value} fields are injected and reused
     * for every {@code proxyManager.builder().build(key, configSupplier)} call.
     */
    private Supplier<BucketConfiguration> bucketConfigSupplier;

    public RateLimitFilter(MeterRegistry meterRegistry,
                           ProxyManager<String> proxyManager) {
        this.meterRegistry = meterRegistry;
        this.proxyManager  = proxyManager;
    }

    /**
     * Constructs the shared {@link BucketConfiguration} after Spring has
     * injected all {@code @Value} properties.
     */
    @Override
    public void init(FilterConfig filterConfig) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(capacity)
                .refillIntervally(refillTokens, Duration.ofSeconds(refillDurationSeconds))
                .build();
        BucketConfiguration config = BucketConfiguration.builder()
                .addLimit(limit)
                .build();
        this.bucketConfigSupplier = () -> config;
    }

    @Override
    public void doFilter(ServletRequest  servletRequest,
                         ServletResponse servletResponse,
                         FilterChain     chain) throws IOException, ServletException {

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

        // Redis key: "rate_limit:<tenantId>" — human-readable, matches ProxyManager<String>
        String bucketKey = KEY_PREFIX + tenantId;

        // Resolve (or lazily create) the tenant's distributed bucket from Redis.
        // proxyManager.builder().build() is idempotent: if the key already
        // exists in Redis the existing state is used; otherwise a fresh bucket
        // is initialised using bucketConfigSupplier.
        ConsumptionProbe probe = proxyManager.builder()
                .build(bucketKey, bucketConfigSupplier)
                .tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            response.setHeader("X-RateLimit-Remaining",
                    String.valueOf(probe.getRemainingTokens()));
            chain.doFilter(request, response);
        } else {
            log.warn("Rate limit exceeded for tenant={}", tenantId);
            meterRegistry.counter("rate.limit.rejections", "tenantId", tenantId).increment();

            long retryAfterSeconds = Duration.ofNanos(probe.getNanosToWaitForRefill())
                    .getSeconds() + 1;   // round up to nearest second

            response.setStatus(429);     // 429 Too Many Requests
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\":\"Rate limit exceeded\",\"retryAfterSeconds\":"
                            + retryAfterSeconds + "}");
        }
    }
}
