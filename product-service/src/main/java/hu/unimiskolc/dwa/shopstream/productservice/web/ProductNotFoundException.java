package hu.unimiskolc.dwa.shopstream.productservice.web;

import org.springframework.http.HttpStatus;

public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(Long id) {
        super("Product " + id + " was not found");
    }

    public HttpStatus status() {
        return HttpStatus.NOT_FOUND;
    }
}
