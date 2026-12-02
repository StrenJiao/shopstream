package hu.unimiskolc.dwa.shopstream.orderservice.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CreateOrderRequest(@NotEmpty @Valid List<OrderItemRequest> items) {
}
