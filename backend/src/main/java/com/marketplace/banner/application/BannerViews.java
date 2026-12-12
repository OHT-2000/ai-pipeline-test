package com.marketplace.banner.application;

import com.marketplace.banner.domain.Banner;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class BannerViews {

    /** The public payload carries no scheduling, no counters and no identifiers. */
    public record PublicBanner(UUID id, String title, String imageUrl, String altText, String targetUrl,
                               String slot) {

        public static PublicBanner from(Banner banner) {
            return new PublicBanner(banner.id(), banner.title(), banner.imageUrl(), banner.altText(),
                    banner.targetUrl(), banner.slot());
        }
    }

    public record AdminBanner(UUID id, String title, UUID mediaId, String imageUrl, String altText,
                              String targetUrl, String slot, Instant startsAt, Instant endsAt, boolean active,
                              int version, Instant createdAt) {

        public static AdminBanner from(Banner banner) {
            return new AdminBanner(banner.id(), banner.title(), banner.mediaId(), banner.imageUrl(),
                    banner.altText(), banner.targetUrl(), banner.slot(), banner.startsAt(), banner.endsAt(),
                    banner.active(), banner.version(), banner.createdAt());
        }
    }

    public record StatView(LocalDate date, int impressions, int clicks) {
    }

    public record CategoryView(UUID id, String slug, String name, int sortOrder, boolean active) {
    }

    private BannerViews() {
    }
}
