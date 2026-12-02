package hu.unimiskolc.dwa.shopstream.cartservice.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CartTest {

    @Test
    void addsIncrementsAndRemovesLines() {
        Cart cart = new Cart("alice");
        cart.addItem(1L, 2);
        cart.addItem(1L, 3);
        cart.addItem(2L, 1);

        assertThat(cart.getItems()).hasSize(2);
        assertThat(cart.totalQuantity()).isEqualTo(6);
        assertThat(cart.getTimeToLive()).isEqualTo(Cart.DEFAULT_TTL_SECONDS);

        cart.setQuantity(1L, 4);
        assertThat(cart.totalQuantity()).isEqualTo(5);

        cart.removeItem(1L);
        assertThat(cart.getItems()).hasSize(1);
        assertThat(cart.getItems().getFirst().getProductId()).isEqualTo(2L);
    }

    @Test
    void zeroQuantityRemovesTheLine() {
        Cart cart = new Cart("alice");
        cart.addItem(1L, 2);
        cart.setQuantity(1L, 0);

        assertThat(cart.getItems()).isEmpty();
    }

    @Test
    void ttlIsTwentyFourHours() {
        assertThat(Cart.DEFAULT_TTL_SECONDS).isEqualTo(86_400L);
    }
}
