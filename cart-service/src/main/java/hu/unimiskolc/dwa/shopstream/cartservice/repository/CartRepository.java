package hu.unimiskolc.dwa.shopstream.cartservice.repository;

import hu.unimiskolc.dwa.shopstream.cartservice.domain.Cart;
import org.springframework.data.repository.CrudRepository;

public interface CartRepository extends CrudRepository<Cart, String> {
}
