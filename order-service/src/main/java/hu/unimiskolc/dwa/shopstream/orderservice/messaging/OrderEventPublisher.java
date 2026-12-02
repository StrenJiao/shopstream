package hu.unimiskolc.dwa.shopstream.orderservice.messaging;

import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final KafkaTemplate<Object, Object> kafkaTemplate;
    private final String topic;

    public OrderEventPublisher(KafkaTemplate<Object, Object> kafkaTemplate,
                               @Value("${app.kafka.topics.order-events:order-events}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publish(OrderEvent event) {
        kafkaTemplate.send(topic, String.valueOf(event.orderId()), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish {} for order {}", event.type(), event.orderId(), error);
                    } else {
                        log.info("Published {} for order {} to {}-{}@{}", event.type(), event.orderId(),
                                result.getRecordMetadata().topic(), result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}
