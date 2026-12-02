package hu.unimiskolc.dwa.shopstream.cartservice.web;

public class EmptyCartException extends RuntimeException {

    public EmptyCartException(String userId) {
        super("Cart of user " + userId + " is empty");
    }
}
