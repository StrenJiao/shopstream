package hu.unimiskolc.dwa.shopstream.productservice.service;

import hu.unimiskolc.dwa.shopstream.common.events.ProductEvent;

import java.util.List;

public record StockReservationResult(boolean reserved, String reason, List<ProductEvent> productUpdates) {

    public static StockReservationResult reserved(List<ProductEvent> updates) {
        return new StockReservationResult(true, null, List.copyOf(updates));
    }

    public static StockReservationResult rejected(String reason) {
        return new StockReservationResult(false, reason, List.of());
    }
}
