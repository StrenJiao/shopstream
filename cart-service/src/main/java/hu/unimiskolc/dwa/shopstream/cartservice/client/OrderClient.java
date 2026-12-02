package hu.unimiskolc.dwa.shopstream.cartservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.math.BigDecimal;
import java.util.List;

@FeignClient(name = "order-service", path = "/orders")
public interface OrderClient {

    @PostMapping
    OrderView create(@RequestBody CreateOrderRequest request);

    @GetMapping("/{id}")
    OrderView findById(@PathVariable("id") Long id);

    record CreateOrderRequest(List<Line> items) {
    }

    record Line(Long productId, int quantity) {
    }

    record OrderView(Long id, String status, BigDecimal totalAmount, String rejectionReason) {
    }
}
