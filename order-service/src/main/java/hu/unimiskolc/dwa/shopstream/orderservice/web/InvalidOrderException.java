package hu.unimiskolc.dwa.shopstream.orderservice.web;

public class InvalidOrderException extends RuntimeException {

    public InvalidOrderException(String message) {
        super(message);
    }
}
