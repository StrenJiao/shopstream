package hu.unimiskolc.dwa.shopstream.cartservice.web.dto;

import hu.unimiskolc.dwa.shopstream.cartservice.domain.Cart;
import hu.unimiskolc.dwa.shopstream.cartservice.domain.CartItem;

import java.util.List;

public record CartResponse(String userId, List<CartLine> items, int totalQuantity, long ttlSeconds) {

    public static CartResponse from(Cart cart) {
        return new CartResponse(cart.getUserId(),
                cart.getItems().stream().map(CartLine::from).toList(),
                cart.totalQuantity(),
                cart.getTimeToLive() == null ? Cart.DEFAULT_TTL_SECONDS : cart.getTimeToLive());
    }

    public record CartLine(Long productId, int quantity) {
        static CartLine from(CartItem item) {
            return new CartLine(item.getProductId(), item.getQuantity());
        }
    }
}
