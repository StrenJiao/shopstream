package hu.unimiskolc.dwa.shopstream.productservice.messaging;

import hu.unimiskolc.dwa.shopstream.common.events.InventoryEvent;
import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import hu.unimiskolc.dwa.shopstream.common.events.OrderEventType;
import hu.unimiskolc.dwa.shopstream.productservice.service.StockReservationResult;
import hu.unimiskolc.dwa.shopstream.productservice.service.StockReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class OrderEventsListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventsListener.class);

    private final StockReservationService stockReservationService;
    private final InventoryEventPublisher inventoryEventPublisher;
    private final ProductEventPublisher productEventPublisher;

    public OrderEventsListener(StockReservationService stockReservationService,
                               InventoryEventPublisher inventoryEventPublisher,
                               ProductEventPublisher productEventPublisher) {
        this.stockReservationService = stockReservationService;
        this.inventoryEventPublisher = inventoryEventPublisher;
        this.productEventPublisher = productEventPublisher;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.order-events:order-events}",
            groupId = "${app.kafka.groups.product-service:product-service}")
    public void onOrderEvent(OrderEvent event) {
        if (event.type() != OrderEventType.PLACED) {
            log.debug("Ignoring {} for order {}", event.type(), event.orderId());
            return;
        }

        StockReservationResult result = stockReservationService.reserve(event);
        if (result.reserved()) {
            inventoryEventPublisher.publish(InventoryEvent.reserved(event.orderId(), Instant.now()));
            result.productUpdates().forEach(productEventPublisher::publish);
        } else {
            inventoryEventPublisher.publish(InventoryEvent.rejected(event.orderId(), result.reason(), Instant.now()));
        }
    }
}
