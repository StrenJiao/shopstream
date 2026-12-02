package hu.unimiskolc.dwa.shopstream.searchservice.web;

import hu.unimiskolc.dwa.shopstream.searchservice.document.ProductDocument;
import hu.unimiskolc.dwa.shopstream.searchservice.repository.ProductSearchRepository;
import hu.unimiskolc.dwa.shopstream.searchservice.service.ProductSearchService;
import hu.unimiskolc.dwa.shopstream.searchservice.web.dto.SearchResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/search")
public class SearchController {

    private final ProductSearchService searchService;
    private final ProductSearchRepository repository;

    public SearchController(ProductSearchService searchService, ProductSearchRepository repository) {
        this.searchService = searchService;
        this.repository = repository;
    }

    @GetMapping
    public SearchResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Double minPrice,
            @RequestParam(required = false) Double maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return searchService.search(q, category, minPrice, maxPrice, page, size);
    }

    /** Small derived-query example from the lecture; the combined query uses ElasticsearchOperations. */
    @GetMapping("/category/{category}")
    public List<ProductDocument> byCategory(@PathVariable String category,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return repository.findByCategory(category, PageRequest.of(Math.max(page, 0), Math.min(size, 100)))
                .getContent();
    }
}
