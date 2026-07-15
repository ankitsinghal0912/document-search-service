package com.search.service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.messaging.DefaultMessageListenerContainer;
import org.springframework.data.mongodb.core.messaging.MessageListenerContainer;

/**
 * Spring Data MongoDB configuration to enable Change Stream CDC.
 * Exposes a DefaultMessageListenerContainer to register asynchronous message listeners.
 */
@Configuration
public class MongoCDCConfig {

    @Bean
    public MessageListenerContainer messageListenerContainer(MongoTemplate mongoTemplate) {
        return new DefaultMessageListenerContainer(mongoTemplate);
    }
}
