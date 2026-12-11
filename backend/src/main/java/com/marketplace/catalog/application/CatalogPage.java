package com.marketplace.catalog.application;

import java.util.List;

public record CatalogPage<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

    public static <T> CatalogPage<T> of(List<T> items, int page, int size, long totalElements) {
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new CatalogPage<>(items, page, size, totalElements, totalPages);
    }
}
