package hu.unimiskolc.dwa.shopstream.searchservice.web.dto;

import hu.unimiskolc.dwa.shopstream.searchservice.document.ProductDocument;

import java.util.List;

public record SearchResponse(
        List<ProductDocument> content,
        long totalElements,
        int page,
        int size,
        int totalPages) {
}
