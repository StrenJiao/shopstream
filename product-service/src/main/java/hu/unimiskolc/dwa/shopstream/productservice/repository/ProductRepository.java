package hu.unimiskolc.dwa.shopstream.productservice.repository;

import hu.unimiskolc.dwa.shopstream.productservice.domain.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * Row-level lock used while reserving stock.  The lock makes concurrent
     * OrderPlaced consumers for the same product serialise instead of both
     * reading the same stock value.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);
}
