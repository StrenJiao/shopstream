package hu.unimiskolc.dwa.shopstream.productservice.service;

import hu.unimiskolc.dwa.shopstream.productservice.domain.Product;
import hu.unimiskolc.dwa.shopstream.productservice.repository.ProductRepository;
import hu.unimiskolc.dwa.shopstream.productservice.web.ProductNotFoundException;
import hu.unimiskolc.dwa.shopstream.productservice.web.dto.ProductRequest;
import hu.unimiskolc.dwa.shopstream.productservice.web.dto.ProductResponse;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductService {

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> findAll() {
        return repository.findAll().stream().map(ProductResponse::from).toList();
    }

    @Cacheable(cacheNames = "products", key = "#id")
    @Transactional(readOnly = true)
    public ProductResponse findById(Long id) {
        return ProductResponse.from(requireEntity(id));
    }

    @Transactional
    public Product create(ProductRequest request) {
        Product product = new Product(request.name(), request.description(), request.category(),
                request.price(), request.stock());
        return repository.save(product);
    }

    @CacheEvict(cacheNames = "products", key = "#id")
    @Transactional
    public Product update(Long id, ProductRequest request) {
        Product product = requireEntity(id);
        product.setName(request.name());
        product.setDescription(request.description());
        product.setCategory(request.category());
        product.setPrice(request.price());
        product.setStock(request.stock());
        return product;
    }

    @CacheEvict(cacheNames = "products", key = "#id")
    @Transactional
    public void delete(Long id) {
        Product product = requireEntity(id);
        repository.delete(product);
    }

    Product requireEntity(Long id) {
        return repository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }
}
