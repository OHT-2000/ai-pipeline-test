package com.marketplace.catalog.application;

import com.marketplace.catalog.domain.CatalogSort;
import com.marketplace.catalog.domain.ListingCard;
import com.marketplace.catalog.domain.ListingSearchCriteria;
import com.marketplace.selling.application.CategoryRepository;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class SearchListings {

    private static final int MAX_SIZE = 100;
    private static final int MIN_KEYWORD = 2;

    private final CatalogRepository repository;
    private final CategoryRepository categories;
    private final CatalogAssembler assembler;

    public SearchListings(CatalogRepository repository, CategoryRepository categories,
                          CatalogAssembler assembler) {
        this.repository = repository;
        this.categories = categories;
        this.assembler = assembler;
    }

    public Result<CatalogPage<ListingCard>> handle(String query, String category, String saleMode,
                                                   String minPrice, String maxPrice, String sort, String page,
                                                   String size) {
        Optional<CatalogSort> parsedSort = CatalogSort.parse(sort);
        if (parsedSort.isEmpty()) {
            return Result.err(invalid("sort", "must be one of newest, ending_soon, price_asc, price_desc"));
        }
        String mode = null;
        if (saleMode != null && !saleMode.isBlank()) {
            mode = saleMode.trim().toUpperCase(java.util.Locale.ROOT);
            if (!"FIXED_PRICE".equals(mode) && !"AUCTION".equals(mode)) {
                return Result.err(invalid("saleMode", "must be FIXED_PRICE or AUCTION"));
            }
        }
        Long min = null;
        if (minPrice != null && !minPrice.isBlank()) {
            min = parseAmount(minPrice);
            if (min == null) {
                return Result.err(invalid("minPriceMinor", "must be a non-negative integer"));
            }
        }
        Long max = null;
        if (maxPrice != null && !maxPrice.isBlank()) {
            max = parseAmount(maxPrice);
            if (max == null) {
                return Result.err(invalid("maxPriceMinor", "must be a non-negative integer"));
            }
        }
        if (min != null && max != null && min > max) {
            return Result.err(invalid("minPriceMinor", "must not exceed maxPriceMinor"));
        }
        if (category != null && !category.isBlank() && categories.findActive().stream()
                .noneMatch(known -> known.slug().equals(category))) {
            return Result.err(invalid("category", "unknown category"));
        }
        int safePage = Math.max(parseInt(page, 1), 1);
        int safeSize = Math.min(Math.max(parseInt(size, 20), 1), MAX_SIZE);
        String keyword = query == null || query.trim().length() < MIN_KEYWORD ? null : query.trim();

        ListingSearchCriteria criteria = new ListingSearchCriteria(keyword,
                category == null || category.isBlank() ? null : category, mode,
                min, max, parsedSort.get(), safePage, safeSize);
        long total = repository.count(criteria);
        List<ListingCard> items = repository.search(criteria, (safePage - 1) * safeSize, safeSize).stream()
                .map(assembler::card).toList();
        return Result.ok(CatalogPage.of(items, safePage, safeSize, total));
    }

    private static Long parseAmount(String raw) {
        try {
            long value = Long.parseLong(raw.trim());
            return value < 0 ? null : value;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException invalid) {
            return fallback;
        }
    }

    private static DomainError invalid(String field, String message) {
        return DomainError.of(ErrorCodes.INVALID_FILTER, "The " + field + " filter " + message);
    }
}
