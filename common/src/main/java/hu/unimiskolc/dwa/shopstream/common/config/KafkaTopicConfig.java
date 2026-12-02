package hu.unimiskolc.dwa.shopstream.common.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the three project topics with three partitions each.  Import this
 * configuration from every service that produces events; creating an existing
 * topic is harmless for KafkaAdmin.
 */
@Configuration
public class KafkaTopicConfig {

    @Bean
    NewTopic orderEventsTopic(
            @Value("${app.kafka.topics.order-events:order-events}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic inventoryEventsTopic(
            @Value("${app.kafka.topics.inventory-events:inventory-events}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic productEventsTopic(
            @Value("${app.kafka.topics.product-events:product-events}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }
}
