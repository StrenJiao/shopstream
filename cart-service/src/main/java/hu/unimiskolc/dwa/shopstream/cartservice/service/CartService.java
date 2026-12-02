package hu.unimiskolc.dwa.shopstream.cartservice.service;

import hu.unimiskolc.dwa.shopstream.cartservice.client.OrderClient;
import hu.unimiskolc.dwa.shopstream.cartservice.domain.Cart;
import hu.unimiskolc.dwa.shopstream.cartservice.repository.CartRepository;
import hu.unimiskolc.dwa.shopstream.cartservice.web.CheckoutRejectedException;
import hu.unimiskolc.dwa.shopstream.cartservice.web.EmptyCartException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);
    private static final Duration CHECKOUT_TIMEOUT = Duration.ofSeconds(8);
    private static final long POLL_MILLIS = 250;

    private final CartRepository cartRepository;
    private final OrderClient orderClient;

    public CartService(CartRepository cartRepository, OrderClient orderClient) {
        this.cartRepository = cartRepository;
        this.orderClient = orderClient;
    }

    public Cart getOrCreate(String userId) {
        return cartRepository.findById(userId).orElseGet(() -> new Cart(userId));
    }

    public Cart addItem(String userId, Long productId, int quantity) {
        Cart cart = getOrCreate(userId);
        cart.addItem(productId, quantity);
        return cartRepository.save(cart);
    }

    public Cart setQuantity(String userId, Long productId, int quantity) {
        Cart cart = getOrCreate(userId);
        cart.setQuantity(productId, quantity);
        return cartRepository.save(cart);
    }

    public Cart removeItem(String userId, Long productId) {
        Cart cart = getOrCreate(userId);
        cart.removeItem(productId);
        return cartRepository.save(cart);
    }

    public void clear(String userId) {
        cartRepository.findById(userId).ifPresent(cartRepository::delete);
    }

    /**
     * Turns the cart into an order.  The cart is cleared only after the order
     * reaches CONFIRMED.  A rejection keeps the cart intact; a still-PENDING
     * order (slow Kafka path) also keeps it and returns 202, because deleting it
     * before the outcome is known would lose the customer's choices.
     */
    public CheckoutResult checkout(String userId) {
        Cart cart = getOrCreate(userId);
        if (cart.getItems().isEmpty()) {
            throw new EmptyCartException(userId);
        }

        OrderClient.CreateOrderRequest request = new OrderClient.CreateOrderRequest(
                cart.getItems().stream()
                        .map(item -> new OrderClient.Line(item.getProductId(), item.getQuantity()))
                        .toList());
        OrderClient.OrderView order = orderClient.create(request);
        log.info("Checkout for user {} created order {} with status {}", userId, order.id(), order.status());

        Instant deadline = Instant.now().plus(CHECKOUT_TIMEOUT);
        while ("PENDING".equals(order.status()) && Instant.now().isBefore(deadline)) {
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
            order = orderClient.findById(order.id());
        }

        if ("CONFIRMED".equals(order.status())) {
            cartRepository.findById(userId).ifPresent(cartRepository::delete);
            log.info("Checkout order {} confirmed; cart {} cleared", order.id(), userId);
            return new CheckoutResult(order, true, false);
        }
        if ("REJECTED".equals(order.status())) {
            throw new CheckoutRejectedException(order);
        }
        log.info("Checkout order {} is still PENDING; cart {} kept", order.id(), userId);
        return new CheckoutResult(order, false, true);
    }

    public record CheckoutResult(OrderClient.OrderView order, boolean cartCleared, boolean pending) {
    }
}
