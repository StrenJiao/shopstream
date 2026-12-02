package hu.unimiskolc.dwa.shopstream.searchservice.service;

import hu.unimiskolc.dwa.shopstream.searchservice.document.ProductDocument;
import hu.unimiskolc.dwa.shopstream.searchservice.web.dto.SearchResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.Criteria;
import org.springframework.data.elasticsearch.core.query.CriteriaQuery;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class ProductSearchService {

    private final ElasticsearchOperations operations;

    public ProductSearchService(ElasticsearchOperations operations) {
        this.operations = operations;
    }

    public SearchResponse search(String text, String category, Double minPrice, Double maxPrice,
                                 int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Criteria criteria = null;
        if (StringUtils.hasText(text)) {
            criteria = new Criteria("name").matches(text.trim())
                    .or(new Criteria("description").matches(text.trim()));
        }
        if (StringUtils.hasText(category)) {
            criteria = and(criteria, new Criteria("category").is(category.trim()));
        }
        if (minPrice != null) {
            criteria = and(criteria, new Criteria("price").greaterThanEqual(minPrice));
        }
        if (maxPrice != null) {
            criteria = and(criteria, new Criteria("price").lessThanEqual(maxPrice));
        }
        if (criteria == null) {
            // match all products, including zero-stock ones
            criteria = new Criteria("stock").greaterThanEqual(0);
        }

        SearchHits<ProductDocument> hits = operations.search(new CriteriaQuery(criteria, pageable),
                ProductDocument.class);
        return new SearchResponse(
                hits.getSearchHits().stream().map(hit -> hit.getContent()).toList(),
                hits.getTotalHits(),
                safePage,
                safeSize,
                hits.getTotalHits() == 0 ? 0 : (int) Math.ceil((double) hits.getTotalHits() / safeSize));
    }

    private Criteria and(Criteria left, Criteria right) {
        return left == null ? right : left.and(right);
    }
}
