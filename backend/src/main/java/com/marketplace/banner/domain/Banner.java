package com.marketplace.banner.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record Banner(UUID id, String title, UUID mediaId, String imageUrl, String altText, String targetUrl,
                     String slot, Instant startsAt, Instant endsAt, boolean active, int version,
                     Instant createdAt, Instant deletedAt) {

    public enum Slot {
        HOME_HERO, CATALOG_SIDE, LISTING_DETAIL;

        public static Optional<Slot> parse(String value) {
            for (Slot slot : values()) {
                if (slot.name().equals(value)) {
                    return Optional.of(slot);
                }
            }
            return Optional.empty();
        }
    }

    /** AC-122: only an active banner inside its window is served. */
    public boolean servableAt(Instant now) {
        return active && deletedAt == null && !startsAt.isAfter(now) && endsAt.isAfter(now);
    }
}
