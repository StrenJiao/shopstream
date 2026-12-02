package hu.unimiskolc.dwa.shopstream.orderservice.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class OrderTest {

    @Test
    void totalsAllLines() {
        Order order = new Order(Instant.now());
        order.addItem(new OrderItem(1L, 2, new BigDecimal("89.90")));
        order.addItem(new OrderItem(2L, 1, new BigDecimal("249.00")));

        assertThat(order.getTotalAmount()).isEqualByComparingTo("428.80");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void pendingOrderCanBeConfirmedOnlyOnce() {
        Order order = new Order(Instant.now());
        order.confirm();
        order.reject("late duplicate");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getRejectionReason()).isNull();
    }

    @Test
    void pendingOrderCanBeRejectedWithReason() {
        Order order = new Order(Instant.now());
        order.reject("out of stock");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo("out of stock");
    }
}
