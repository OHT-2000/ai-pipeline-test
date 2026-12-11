package com.marketplace.access.api;

import com.marketplace.access.application.PageResult;
import java.util.List;

public record PageView<T>(List<T> items, int page, int size, long totalItems) {

    public static <T> PageView<T> of(PageResult<T> result, java.util.function.Function<T, T> identity) {
        return new PageView<>(result.items().stream().map(identity).toList(), result.page(), result.size(),
                result.totalItems());
    }
}
