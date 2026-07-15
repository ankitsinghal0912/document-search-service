package com.search.service.health;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.mongodb.client.MongoClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Custom health indicator that checks all four external dependencies.
 *
 * Exposed at: GET /actuator/health
 *
 * Returns:
 *   HTTP 200 — all dependencies UP
 *   HTTP 503 — one or more dependencies DOWN (includes per-dependency detail)
 *
 * This feeds into load-balancer health probes; a 503 response will pull
 * the instance out of the rotation in production.
 */
@Slf4j
@Component("searchService")
@RequiredArgsConstructor
public class SearchServiceHealthIndicator implements HealthIndicator {

    private final ElasticsearchClient  esClient;
    private final MongoClient          mongoClient;
    private final StringRedisTemplate  redisTemplate;
    private final RabbitTemplate       rabbitTemplate;

    @Override
    public Health health() {
        Map<String, Object> details = new LinkedHashMap<>();
        boolean allUp = true;

        // ─── Elasticsearch ──────────────────────────────────────────────────
        try {
            boolean alive = esClient.ping().value();
            details.put("elasticsearch", alive ? "UP" : "DOWN");
            if (!alive) allUp = false;
        } catch (Exception e) {
            details.put("elasticsearch", "DOWN: " + e.getMessage());
            allUp = false;
        }

        // ─── MongoDB ────────────────────────────────────────────────────────
        try {
            mongoClient.getDatabase("admin").runCommand(new Document("ping", 1));
            details.put("mongodb", "UP");
        } catch (Exception e) {
            details.put("mongodb", "DOWN: " + e.getMessage());
            allUp = false;
        }

        // ─── Redis ──────────────────────────────────────────────────────────
        try {
            String pong = redisTemplate.getConnectionFactory()
                    .getConnection().ping();
            details.put("redis", "PONG".equalsIgnoreCase(pong) ? "UP" : "DEGRADED");
        } catch (Exception e) {
            details.put("redis", "DOWN: " + e.getMessage());
            allUp = false;
        }

        // ─── RabbitMQ ───────────────────────────────────────────────────────
        try {
            rabbitTemplate.execute(channel -> {
                channel.queueDeclarePassive("document-indexing-queue");
                return null;
            });
            details.put("rabbitmq", "UP");
        } catch (Exception e) {
            details.put("rabbitmq", "DOWN: " + e.getMessage());
            allUp = false;
        }

        return allUp
                ? Health.up().withDetails(details).build()
                : Health.down().withDetails(details).build();
    }
}
