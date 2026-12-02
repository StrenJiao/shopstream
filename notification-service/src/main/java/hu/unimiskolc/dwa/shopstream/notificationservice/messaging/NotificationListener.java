package hu.unimiskolc.dwa.shopstream.notificationservice.messaging;

import hu.unimiskolc.dwa.shopstream.common.events.InventoryEvent;
import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import hu.unimiskolc.dwa.shopstream.common.events.OrderEventType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    /** In-memory guard against duplicate final events from a Kafka replay. */
    private final Set<Long> notifiedOrders = ConcurrentHashMap.newKeySet();

    @KafkaListener(
            topics = "${app.kafka.topics.order-events:order-events}",
            groupId = "${app.kafka.groups.notification-service:notification-service}")
    public void onOrderEvent(OrderEvent event) {
        switch (event.type()) {
            case PLACED -> log.info("email: order {} received and is waiting for stock", event.orderId());
            case CONFIRMED -> notifyFinal(event, "confirmed");
            case REJECTED -> notifyFinal(event, "rejected: " + event.reason());
        }
    }

    @KafkaListener(
            topics = "${app.kafka.topics.inventory-events:inventory-events}",
            groupId = "${app.kafka.groups.notification-service:notification-service}")
    public void onInventoryEvent(InventoryEvent event) {
        log.info("inventory update for order {}: {}", event.orderId(), event.type());
    }

    private void notifyFinal(OrderEvent event, String result) {
        if (notifiedOrders.add(event.orderId())) {
            log.info("email: order {} was {} - notification sent to the customer", event.orderId(), result);
        } else {
            log.debug("Order {} was already notified", event.orderId());
        }
    }
}
