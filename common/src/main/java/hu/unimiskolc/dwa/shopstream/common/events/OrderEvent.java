package hu.unimiskolc.dwa.shopstream.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * One message type for the {@code order-events} topic.
 *
 * <p>The {@link OrderEventType} discriminator keeps the topic strongly typed while
 * allowing the three lifecycle events required by the project (OrderPlaced,
 * OrderConfirmed, OrderRejected) to share the same JSON contract.  A single
 * contract avoids polymorphic type headers and makes the consumers tolerant of
 * event replay.</p>
 */
public record OrderEvent(
        Long orderId,
        OrderEventType type,
        List<OrderLine> items,
        BigDecimal totalAmount,
        String reason,
        Instant occurredAt) {

    public OrderEvent {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static OrderEvent placed(Long orderId, List<OrderLine> items,
                                    BigDecimal totalAmount, Instant occurredAt) {
        return new OrderEvent(orderId, OrderEventType.PLACED, items, totalAmount, null, occurredAt);
    }

    public static OrderEvent confirmed(Long orderId, Instant occurredAt) {
        return new OrderEvent(orderId, OrderEventType.CONFIRMED, List.of(), null, null, occurredAt);
    }

    public static OrderEvent rejected(Long orderId, String reason, Instant occurredAt) {
        return new OrderEvent(orderId, OrderEventType.REJECTED, List.of(), null, reason, occurredAt);
    }

    /** A priced line of the placed order. */
    public record OrderLine(Long productId, Integer quantity, BigDecimal unitPrice) {
    }
}
