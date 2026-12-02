package hu.unimiskolc.dwa.shopstream.cartservice.web.dto;

import hu.unimiskolc.dwa.shopstream.cartservice.client.OrderClient;

import java.math.BigDecimal;

public record CheckoutResponse(
        Long orderId,
        String status,
        boolean cartCleared,
        BigDecimal totalAmount,
        String message) {

    public static CheckoutResponse from(OrderClient.OrderView order, boolean cartCleared, boolean pending) {
        String message;
        if (pending) {
            message = "Order is still pending; the cart was kept";
        } else if ("CONFIRMED".equals(order.status())) {
            message = "Order confirmed and cart cleared";
        } else if ("REJECTED".equals(order.status())) {
            message = "Order rejected; the cart was kept";
        } else {
            message = "Order is " + order.status() + "; the cart was kept";
        }
        return new CheckoutResponse(order.id(), order.status(), cartCleared, order.totalAmount(), message);
    }
}
