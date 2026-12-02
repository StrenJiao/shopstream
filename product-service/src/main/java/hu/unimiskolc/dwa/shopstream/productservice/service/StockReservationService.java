package hu.unimiskolc.dwa.shopstream.productservice.service;

import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import hu.unimiskolc.dwa.shopstream.common.events.ProductEvent;
import hu.unimiskolc.dwa.shopstream.productservice.domain.ProcessedOrder;
import hu.unimiskolc.dwa.shopstream.productservice.domain.Product;
import hu.unimiskolc.dwa.shopstream.productservice.repository.ProcessedOrderRepository;
import hu.unimiskolc.dwa.shopstream.productservice.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class StockReservationService {

    private static final Logger log = LoggerFactory.getLogger(StockReservationService.class);

    private final ProductRepository productRepository;
    private final ProcessedOrderRepository processedOrderRepository;

    public StockReservationService(ProductRepository productRepository,
                                   ProcessedOrderRepository processedOrderRepository) {
        this.productRepository = productRepository;
        this.processedOrderRepository = processedOrderRepository;
    }

    /**
     * Reserves all lines of an order in one database transaction.  Either every
     * line is decremented or no line is touched.  The processed-orders row is
     * written in the same transaction, which makes the operation idempotent.
     */
    @CacheEvict(cacheNames = "products", allEntries = true)
    @Transactional
    public StockReservationResult reserve(OrderEvent event) {
        Optional<ProcessedOrder> previous = processedOrderRepository.findById(event.orderId());
        if (previous.isPresent()) {
            ProcessedOrder processed = previous.get();
            log.info("Order {} was already processed as {} - replay ignored", event.orderId(), processed.getOutcome());
            return processed.getOutcome() == ProcessedOrder.Outcome.RESERVED
                    ? StockReservationResult.reserved(List.of())
                    : StockReservationResult.rejected(processed.getReason());
        }

        Map<Long, Integer> quantities = aggregate(event);
        if (quantities.isEmpty()) {
            return reject(event, "Order contains no items");
        }
        if (quantities.values().stream().anyMatch(quantity -> quantity <= 0)) {
            return reject(event, "Every quantity must be positive");
        }

        Map<Long, Product> lockedProducts = new LinkedHashMap<>();
        for (Map.Entry<Long, Integer> line : quantities.entrySet()) {
            Optional<Product> product = productRepository.findByIdForUpdate(line.getKey());
            if (product.isEmpty()) {
                return reject(event, "Product " + line.getKey() + " does not exist");
            }
            Product value = product.get();
            if (value.getStock() < line.getValue()) {
                return reject(event, "Not enough stock for product " + line.getKey()
                        + " (requested " + line.getValue() + ", available " + value.getStock() + ")");
            }
            lockedProducts.put(line.getKey(), value);
        }

        List<ProductEvent> updates = new ArrayList<>();
        Instant now = Instant.now();
        for (Map.Entry<Long, Integer> line : quantities.entrySet()) {
            Product product = lockedProducts.get(line.getKey());
            product.reserve(line.getValue());
            updates.add(ProductEvent.updated(product.getId(), product.getName(), product.getDescription(),
                    product.getCategory(), product.getPrice(), product.getStock(), now));
        }

        processedOrderRepository.save(new ProcessedOrder(event.orderId(), ProcessedOrder.Outcome.RESERVED,
                null, now));
        log.info("Reserved stock for order {}: {}", event.orderId(), quantities);
        return StockReservationResult.reserved(updates);
    }

    private StockReservationResult reject(OrderEvent event, String reason) {
        processedOrderRepository.save(new ProcessedOrder(event.orderId(), ProcessedOrder.Outcome.REJECTED,
                reason, Instant.now()));
        log.info("Rejected order {}: {}", event.orderId(), reason);
        return StockReservationResult.rejected(reason);
    }

    private Map<Long, Integer> aggregate(OrderEvent event) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderEvent.OrderLine line : event.items()) {
            if (line.productId() == null) {
                continue;
            }
            int quantity = line.quantity() == null ? 0 : line.quantity();
            quantities.merge(line.productId(), quantity, Math::addExact);
        }
        return quantities;
    }
}
