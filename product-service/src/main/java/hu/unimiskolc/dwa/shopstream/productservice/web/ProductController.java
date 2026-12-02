package hu.unimiskolc.dwa.shopstream.productservice.web;

import hu.unimiskolc.dwa.shopstream.common.events.ProductEvent;
import hu.unimiskolc.dwa.shopstream.productservice.domain.Product;
import hu.unimiskolc.dwa.shopstream.productservice.messaging.ProductEventPublisher;
import hu.unimiskolc.dwa.shopstream.productservice.service.ProductService;
import hu.unimiskolc.dwa.shopstream.productservice.web.dto.ProductRequest;
import hu.unimiskolc.dwa.shopstream.productservice.web.dto.ProductResponse;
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

import java.net.URI;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;
    private final ProductEventPublisher eventPublisher;

    public ProductController(ProductService productService, ProductEventPublisher eventPublisher) {
        this.productService = productService;
        this.eventPublisher = eventPublisher;
    }

    @GetMapping
    public List<ProductResponse> findAll() {
        return productService.findAll();
    }

    @GetMapping("/{id}")
    public ProductResponse findById(@PathVariable Long id) {
        return productService.findById(id);
    }

    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        Product product = productService.create(request);
        eventPublisher.publish(ProductEvent.created(product.getId(), product.getName(),
                product.getDescription(), product.getCategory(), product.getPrice(), product.getStock(),
                Instant.now()));
        return ResponseEntity.created(URI.create("/products/" + product.getId()))
                .body(ProductResponse.from(product));
    }

    @PutMapping("/{id}")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        Product product = productService.update(id, request);
        eventPublisher.publish(ProductEvent.updated(product.getId(), product.getName(),
                product.getDescription(), product.getCategory(), product.getPrice(), product.getStock(),
                Instant.now()));
        return ProductResponse.from(product);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        productService.delete(id);
        eventPublisher.publish(ProductEvent.deleted(id, Instant.now()));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
