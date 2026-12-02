package hu.unimiskolc.dwa.shopstream.common.events;

import java.time.Instant;

/** Message type for the {@code inventory-events} topic. */
public record InventoryEvent(
        Long orderId,
        InventoryEventType type,
        String reason,
        Instant occurredAt) {

    public static InventoryEvent reserved(Long orderId, Instant occurredAt) {
        return new InventoryEvent(orderId, InventoryEventType.STOCK_RESERVED, null, occurredAt);
    }

    public static InventoryEvent rejected(Long orderId, String reason, Instant occurredAt) {
        return new InventoryEvent(orderId, InventoryEventType.STOCK_REJECTED, reason, occurredAt);
    }
}
