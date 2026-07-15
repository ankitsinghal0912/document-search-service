package com.search.service.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/**
 * Automates Elasticsearch index creation on startup if it doesn't already exist.
 * Loads settings and mappings (custom ngram and edge_ngram/e-gram analyzers)
 * from resources/elasticsearch/ JSON files.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ElasticsearchIndexInitializer {

    private final ElasticsearchClient esClient;
    private final ResourceLoader resourceLoader;

    @Value("${app.elasticsearch.index-name:documents}")
    private String indexName;

    @PostConstruct
    public void initializeIndex() {
        try {
            boolean exists = esClient.indices().exists(e -> e.index(indexName)).value();
            if (exists) {
                log.info("Elasticsearch index '{}' already exists. Skipping initialization.", indexName);
                return;
            }

            log.info("Elasticsearch index '{}' does not exist. Creating with custom settings and mappings...", indexName);

            Resource settingsResource = resourceLoader.getResource("classpath:elasticsearch/settings.json");
            Resource mappingsResource = resourceLoader.getResource("classpath:elasticsearch/mappings.json");

            try (InputStream settingsStream = settingsResource.getInputStream();
                 InputStream mappingsStream = mappingsResource.getInputStream()) {

                // Create index using settings and mappings loaded from JSON streams
                esClient.indices().create(c -> c
                        .index(indexName)
                        .withJson(settingsStream)
                        .withJson(mappingsStream)
                );
                log.info("Successfully created Elasticsearch index '{}' with custom analyzers.", indexName);
            }
        } catch (Exception e) {
            log.error("Failed to initialize Elasticsearch index '{}' on startup", indexName, e);
        }
    }
}
