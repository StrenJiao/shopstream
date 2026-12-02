package hu.unimiskolc.dwa.shopstream.cartservice.web;

import hu.unimiskolc.dwa.shopstream.cartservice.domain.Cart;
import hu.unimiskolc.dwa.shopstream.cartservice.service.CartService;
import hu.unimiskolc.dwa.shopstream.cartservice.web.dto.AddItemRequest;
import hu.unimiskolc.dwa.shopstream.cartservice.web.dto.CartResponse;
import hu.unimiskolc.dwa.shopstream.cartservice.web.dto.CheckoutResponse;
import hu.unimiskolc.dwa.shopstream.cartservice.web.dto.UpdateQuantityRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/carts")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping("/{userId}")
    public CartResponse get(@PathVariable String userId) {
        return CartResponse.from(cartService.getOrCreate(userId));
    }

    @PostMapping("/{userId}/items")
    public CartResponse addItem(@PathVariable String userId, @Valid @RequestBody AddItemRequest request) {
        Cart cart = cartService.addItem(userId, request.productId(), request.quantity());
        return CartResponse.from(cart);
    }

    @PutMapping("/{userId}/items/{productId}")
    public CartResponse updateQuantity(@PathVariable String userId, @PathVariable Long productId,
                                       @Valid @RequestBody UpdateQuantityRequest request) {
        Cart cart = cartService.setQuantity(userId, productId, request.quantity());
        return CartResponse.from(cart);
    }

    @DeleteMapping("/{userId}/items/{productId}")
    public ResponseEntity<Void> removeItem(@PathVariable String userId, @PathVariable Long productId) {
        cartService.removeItem(userId, productId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> clear(@PathVariable String userId) {
        cartService.clear(userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/checkout")
    public ResponseEntity<CheckoutResponse> checkout(@PathVariable String userId) {
        CartService.CheckoutResult result = cartService.checkout(userId);
        HttpStatus status = result.pending() ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .body(CheckoutResponse.from(result.order(), result.cartCleared(), result.pending()));
    }
}
