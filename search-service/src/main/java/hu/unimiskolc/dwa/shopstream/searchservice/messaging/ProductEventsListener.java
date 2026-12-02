package hu.unimiskolc.dwa.shopstream.searchservice.messaging;

import hu.unimiskolc.dwa.shopstream.common.events.ProductEvent;
import hu.unimiskolc.dwa.shopstream.searchservice.document.ProductDocument;
import hu.unimiskolc.dwa.shopstream.searchservice.repository.ProductSearchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ProductEventsListener {

    private static final Logger log = LoggerFactory.getLogger(ProductEventsListener.class);

    private final ProductSearchRepository repository;

    public ProductEventsListener(ProductSearchRepository repository) {
        this.repository = repository;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.product-events:product-events}",
            groupId = "${app.kafka.groups.search-service:search-service}")
    public void onProductEvent(ProductEvent event) {
        switch (event.type()) {
            case CREATED, UPDATED -> {
                ProductDocument saved = repository.save(ProductDocument.from(event));
                log.info("Indexed product {} ({})", saved.getId(), event.type());
            }
            case DELETED -> repository.findById(String.valueOf(event.productId())).ifPresentOrElse(document -> {
                repository.delete(document);
                log.info("Removed product {} from index", event.productId());
            }, () -> log.debug("Product {} was not in the index", event.productId()));
        }
    }
}
