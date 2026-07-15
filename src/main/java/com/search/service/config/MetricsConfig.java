package com.search.service.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

/**
 * Custom metrics configuration for Prometheus/Micrometer.
 * Registers a gauge to track the state of the Resilience4j Elasticsearch Circuit Breaker.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class MetricsConfig {

    private final MeterRegistry meterRegistry;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    @PostConstruct
    public void registerMetricsGauges() {
        try {
            CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("elasticsearch");
            if (cb != null) {
                Gauge.builder("es.circuit.breaker.state", cb, cbInstance -> {
                    switch (cbInstance.getState()) {
                        case CLOSED:
                            return 0.0;
                        case HALF_OPEN:
                            return 1.0;
                        case OPEN:
                            return 2.0;
                        default:
                            return -1.0;
                    }
                })
                .description("State of the Elasticsearch Circuit Breaker (0=CLOSED, 1=HALF_OPEN, 2=OPEN)")
                .register(meterRegistry);

                log.info("Successfully registered custom Gauge metric: es.circuit.breaker.state");
            }
        } catch (Exception e) {
            log.warn("Resilience4j elasticsearch circuit breaker not found during gauge registration: {}", e.getMessage());
        }
    }
}
