package hu.unimiskolc.dwa.shopstream.orderservice.service;

import feign.FeignException;
import hu.unimiskolc.dwa.shopstream.common.events.InventoryEvent;
import hu.unimiskolc.dwa.shopstream.common.events.InventoryEventType;
import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import hu.unimiskolc.dwa.shopstream.orderservice.client.ProductClient;
import hu.unimiskolc.dwa.shopstream.orderservice.domain.Order;
import hu.unimiskolc.dwa.shopstream.orderservice.domain.OrderItem;
import hu.unimiskolc.dwa.shopstream.orderservice.domain.OrderStatus;
import hu.unimiskolc.dwa.shopstream.orderservice.repository.OrderRepository;
import hu.unimiskolc.dwa.shopstream.orderservice.web.InvalidOrderException;
import hu.unimiskolc.dwa.shopstream.orderservice.web.OrderNotFoundException;
import hu.unimiskolc.dwa.shopstream.orderservice.web.dto.CreateOrderRequest;
import hu.unimiskolc.dwa.shopstream.orderservice.web.dto.OrderItemRequest;
import hu.unimiskolc.dwa.shopstream.orderservice.web.dto.OrderResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final ProductClient productClient;

    public OrderService(OrderRepository orderRepository, ProductClient productClient) {
        this.orderRepository = orderRepository;
        this.productClient = productClient;
    }

    /**
     * Prices the requested lines through product-service and stores the order as
     * PENDING.  Stock is deliberately not checked here: product-service owns the
     * stock and answers asynchronously on inventory-events.
     */
    @Transactional
    public Order create(CreateOrderRequest request) {
        Order order = new Order(Instant.now());
        for (OrderItemRequest line : request.items()) {
            ProductClient.ProductDto product;
            try {
                product = productClient.findById(line.productId());
            } catch (FeignException.NotFound exception) {
                throw new InvalidOrderException("Product " + line.productId() + " does not exist");
            } catch (FeignException exception) {
                throw new InvalidOrderException("product-service is unavailable: " + exception.getMessage());
            }
            if (product == null || product.price() == null) {
                throw new InvalidOrderException("Product " + line.productId() + " has no price");
            }
            order.addItem(new OrderItem(product.id(), line.quantity(), product.price()));
        }
        Order saved = orderRepository.save(order);
        log.info("Created order {} with {} line(s), total {}", saved.getId(), saved.getItems().size(),
                saved.getTotalAmount());
        return saved;
    }

    @Transactional(readOnly = true)
    public OrderResponse findById(Long id) {
        return OrderResponse.from(orderRepository.findWithItemsById(id)
                .orElseThrow(() -> new OrderNotFoundException(id)));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> findAll() {
        return orderRepository.findAllWithItems().stream().map(OrderResponse::from).toList();
    }

    /**
     * Applies an inventory outcome exactly once.  Duplicate or out-of-order events
     * for an order that is no longer PENDING are ignored.
     *
     * @return the final order event to publish after the transaction commits, if
     *         this event changed the order
     */
    @Transactional
    public Optional<OrderEvent> applyInventory(InventoryEvent event) {
        Optional<Order> found = orderRepository.findWithItemsById(event.orderId());
        if (found.isEmpty()) {
            log.warn("Received {} for unknown order {}", event.type(), event.orderId());
            return Optional.empty();
        }
        Order order = found.get();
        if (order.getStatus() != OrderStatus.PENDING) {
            log.info("Order {} is already {} - ignoring {}", order.getId(), order.getStatus(), event.type());
            return Optional.empty();
        }

        Instant now = Instant.now();
        if (event.type() == InventoryEventType.STOCK_RESERVED) {
            order.confirm();
            log.info("Order {} confirmed", order.getId());
            return Optional.of(OrderEvent.confirmed(order.getId(), now));
        }
        order.reject(event.reason());
        log.info("Order {} rejected: {}", order.getId(), event.reason());
        return Optional.of(OrderEvent.rejected(order.getId(), event.reason(), now));
    }
}
