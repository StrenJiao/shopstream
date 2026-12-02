package hu.unimiskolc.dwa.shopstream.productservice.repository;

import hu.unimiskolc.dwa.shopstream.productservice.domain.ProcessedOrder;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedOrderRepository extends JpaRepository<ProcessedOrder, Long> {
}
