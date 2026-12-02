package hu.unimiskolc.dwa.shopstream.cartservice.web.dto;

import jakarta.validation.constraints.Min;

public record UpdateQuantityRequest(@Min(0) int quantity) {
}
