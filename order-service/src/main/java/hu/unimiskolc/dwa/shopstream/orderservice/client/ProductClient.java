package hu.unimiskolc.dwa.shopstream.orderservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.math.BigDecimal;

@FeignClient(name = "product-service", path = "/products")
public interface ProductClient {

    @GetMapping("/{id}")
    ProductDto findById(@PathVariable("id") Long id);

    record ProductDto(Long id, String name, String description, String category,
                      BigDecimal price, Integer stock) {
    }
}
