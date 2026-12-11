package com.marketplace.access.application;

import java.util.List;

/** RULE-603 pagination envelope: items, page, size, totalItems. */
public record PageResult<T>(List<T> items, int page, int size, long totalItems) {

    public static <T> PageResult<T> of(List<T> items, int page, int size, long totalItems) {
        return new PageResult<>(items, page, size, totalItems);
    }
}
