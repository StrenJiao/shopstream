package hu.unimiskolc.dwa.shopstream.cartservice.web;

import feign.FeignException;
import hu.unimiskolc.dwa.shopstream.cartservice.web.dto.CheckoutResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(EmptyCartException.class)
    public ProblemDetail emptyCart(EmptyCartException exception) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        detail.setTitle("Cart is empty");
        return detail;
    }

    @ExceptionHandler(CheckoutRejectedException.class)
    public ProblemDetail rejected(CheckoutRejectedException exception) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        detail.setTitle("Order rejected");
        detail.setType(URI.create("https://shopstream.local/problems/order-rejected"));
        detail.setProperty("order", CheckoutResponse.from(exception.order(), false, false));
        return detail;
    }

    @ExceptionHandler(FeignException.class)
    public ProblemDetail downstream(FeignException exception) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "A downstream service could not be called");
        detail.setTitle("Checkout unavailable");
        detail.setProperty("downstreamStatus", exception.status());
        return detail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validation(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "The request contains invalid fields");
        detail.setTitle("Validation failed");
        detail.setProperty("fields", fields);
        return detail;
    }
}
