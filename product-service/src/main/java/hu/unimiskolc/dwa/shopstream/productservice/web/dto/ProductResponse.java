package hu.unimiskolc.dwa.shopstream.productservice.web.dto;

import hu.unimiskolc.dwa.shopstream.productservice.domain.Product;

import java.io.Serializable;
import java.math.BigDecimal;

/** Serializable because Redis caches this response value with the default JDK serializer. */
public record ProductResponse(
        Long id,
        String name,
        String description,
        String category,
        BigDecimal price,
        int stock) implements Serializable {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getCategory(), product.getPrice(), product.getStock());
    }
}
