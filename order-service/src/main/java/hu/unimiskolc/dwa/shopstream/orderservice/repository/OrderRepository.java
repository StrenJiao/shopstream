package hu.unimiskolc.dwa.shopstream.orderservice.repository;

import hu.unimiskolc.dwa.shopstream.orderservice.domain.Order;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = "items")
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findWithItemsById(@Param("id") Long id);

    @EntityGraph(attributePaths = "items")
    @Query("select distinct o from Order o order by o.id desc")
    List<Order> findAllWithItems();
}
