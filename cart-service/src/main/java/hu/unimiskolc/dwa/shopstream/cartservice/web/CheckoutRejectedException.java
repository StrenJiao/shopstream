package hu.unimiskolc.dwa.shopstream.cartservice.web;

import hu.unimiskolc.dwa.shopstream.cartservice.client.OrderClient;

public class CheckoutRejectedException extends RuntimeException {

    private final transient OrderClient.OrderView order;

    public CheckoutRejectedException(OrderClient.OrderView order) {
        super(order.rejectionReason() == null ? "Order was rejected" : order.rejectionReason());
        this.order = order;
    }

    public OrderClient.OrderView order() {
        return order;
    }
}
