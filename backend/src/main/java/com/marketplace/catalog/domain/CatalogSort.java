package com.marketplace.catalog.domain;

import java.util.Locale;
import java.util.Optional;

/** RULE-603: the four orders the catalog offers. Unknown values are a filter error, not a fallback. */
public enum CatalogSort {
    NEWEST,
    ENDING_SOON,
    PRICE_ASC,
    PRICE_DESC;

    public static Optional<CatalogSort> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.of(NEWEST);
        }
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException unknown) {
            return Optional.empty();
        }
    }
}
