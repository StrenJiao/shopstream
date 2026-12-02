package hu.unimiskolc.dwa.shopstream.orderservice.web;

import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import hu.unimiskolc.dwa.shopstream.orderservice.domain.Order;
import hu.unimiskolc.dwa.shopstream.orderservice.messaging.OrderEventPublisher;
import hu.unimiskolc.dwa.shopstream.orderservice.service.OrderService;
import hu.unimiskolc.dwa.shopstream.orderservice.web.dto.CreateOrderRequest;
import hu.unimiskolc.dwa.shopstream.orderservice.web.dto.OrderResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderEventPublisher eventPublisher;

    public OrderController(OrderService orderService, OrderEventPublisher eventPublisher) {
        this.orderService = orderService;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest request) {
        Order order = orderService.create(request);
        List<OrderEvent.OrderLine> lines = order.getItems().stream()
                .map(item -> new OrderEvent.OrderLine(item.getProductId(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        eventPublisher.publish(OrderEvent.placed(order.getId(), lines, order.getTotalAmount(), Instant.now()));
        return ResponseEntity.created(URI.create("/orders/" + order.getId()))
                .body(OrderResponse.from(order));
    }

    @GetMapping("/{id}")
    public OrderResponse findById(@PathVariable Long id) {
        return orderService.findById(id);
    }

    @GetMapping
    public List<OrderResponse> findAll() {
        return orderService.findAll();
    }
}
