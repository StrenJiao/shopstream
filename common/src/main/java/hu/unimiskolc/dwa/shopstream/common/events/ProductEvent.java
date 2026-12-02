package hu.unimiskolc.dwa.shopstream.common.events;

import java.math.BigDecimal;
import java.time.Instant;

/** Message type for the {@code product-events} topic. */
public record ProductEvent(
        Long productId,
        ProductEventType type,
        String name,
        String description,
        String category,
        BigDecimal price,
        Integer stock,
        Instant occurredAt) {

    public static ProductEvent created(Long id, String name, String description, String category,
                                       BigDecimal price, int stock, Instant at) {
        return new ProductEvent(id, ProductEventType.CREATED, name, description, category, price, stock, at);
    }

    public static ProductEvent updated(Long id, String name, String description, String category,
                                       BigDecimal price, int stock, Instant at) {
        return new ProductEvent(id, ProductEventType.UPDATED, name, description, category, price, stock, at);
    }

    public static ProductEvent deleted(Long id, Instant at) {
        return new ProductEvent(id, ProductEventType.DELETED, null, null, null, null, null, at);
    }
}
