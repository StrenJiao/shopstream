package hu.unimiskolc.dwa.shopstream.orderservice.messaging;

import hu.unimiskolc.dwa.shopstream.common.events.InventoryEvent;
import hu.unimiskolc.dwa.shopstream.orderservice.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryEventsListener {

    private static final Logger log = LoggerFactory.getLogger(InventoryEventsListener.class);

    private final OrderService orderService;
    private final OrderEventPublisher orderEventPublisher;

    public InventoryEventsListener(OrderService orderService, OrderEventPublisher orderEventPublisher) {
        this.orderService = orderService;
        this.orderEventPublisher = orderEventPublisher;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.inventory-events:inventory-events}",
            groupId = "${app.kafka.groups.order-service:order-service}")
    public void onInventoryEvent(InventoryEvent event) {
        log.info("Received {} for order {}", event.type(), event.orderId());
        orderService.applyInventory(event).ifPresent(orderEventPublisher::publish);
    }
}
