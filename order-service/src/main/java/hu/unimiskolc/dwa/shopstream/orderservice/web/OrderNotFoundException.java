package hu.unimiskolc.dwa.shopstream.orderservice.web;

import org.springframework.http.HttpStatus;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(Long id) {
        super("Order " + id + " was not found");
    }

    public HttpStatus status() {
        return HttpStatus.NOT_FOUND;
    }
}
