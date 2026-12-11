package com.marketplace.catalog.domain;

/** A validated catalog query. Every field is optional except page, size and sort. */
public record ListingSearchCriteria(String query, String categorySlug, String saleMode, Long minPriceMinor,
                                    Long maxPriceMinor, CatalogSort sort, int page, int size) {
}
