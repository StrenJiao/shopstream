package hu.unimiskolc.dwa.shopstream.productservice.messaging;

import hu.unimiskolc.dwa.shopstream.common.events.ProductEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class ProductEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ProductEventPublisher.class);

    private final KafkaTemplate<Object, Object> kafkaTemplate;
    private final String topic;

    public ProductEventPublisher(KafkaTemplate<Object, Object> kafkaTemplate,
                                 @Value("${app.kafka.topics.product-events:product-events}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publish(ProductEvent event) {
        kafkaTemplate.send(topic, String.valueOf(event.productId()), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish {} for product {}", event.type(), event.productId(), error);
                    } else {
                        log.info("Published {} for product {} to {}-{}@{}", event.type(), event.productId(),
                                result.getRecordMetadata().topic(), result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}
