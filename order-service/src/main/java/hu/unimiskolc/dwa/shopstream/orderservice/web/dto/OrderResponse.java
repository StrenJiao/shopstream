package hu.unimiskolc.dwa.shopstream.orderservice.web.dto;

import hu.unimiskolc.dwa.shopstream.orderservice.domain.Order;
import hu.unimiskolc.dwa.shopstream.orderservice.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        OrderStatus status,
        List<OrderLineResponse> items,
        BigDecimal totalAmount,
        String rejectionReason,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getStatus(),
                order.getItems().stream()
                        .map(item -> new OrderLineResponse(item.getProductId(), item.getQuantity(),
                                item.getUnitPrice(), item.getLineTotal()))
                        .toList(),
                order.getTotalAmount(), order.getRejectionReason(), order.getCreatedAt(), order.getUpdatedAt());
    }

    public record OrderLineResponse(Long productId, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {
    }
}
