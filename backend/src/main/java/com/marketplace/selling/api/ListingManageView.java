package com.marketplace.selling.api;

import com.marketplace.platform.money.Money;
import com.marketplace.selling.application.ImageView;
import com.marketplace.selling.application.ListingView;
import com.marketplace.selling.domain.AuctionTerms;
import com.marketplace.selling.domain.Listing;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ListingManageView(UUID id, String status, int version, String title, String description,
                                CategoryView category, String condition, String saleMode, Money price,
                                AuctionView auction, List<ImageDto> images, Instant publishedAt,
                                Instant archivedAt, String suspendedReasonCode, Instant createdAt,
                                Instant updatedAt) {

    public static ListingManageView from(ListingView view) {
        Listing listing = view.listing();
        return new ListingManageView(listing.id(), listing.status().name(), listing.version(), listing.title(),
                listing.description(),
                view.category() == null ? null
                        : new CategoryView(view.category().id(), view.category().slug(), view.category().name()),
                listing.condition().name(), listing.saleMode().name(), listing.price(),
                AuctionView.from(listing.auction()),
                view.images().stream().map(ImageDto::from).toList(),
                listing.publishedAt(), listing.archivedAt(), listing.suspendedReasonCode(),
                listing.createdAt(), listing.updatedAt());
    }

    public record CategoryView(UUID id, String slug, String name) {
    }

    public record AuctionView(Money startPrice, Money reservePrice, Money buyNowPrice, Money minimumIncrement,
                              Instant endsAt) {

        static AuctionView from(AuctionTerms terms) {
            return terms == null ? null : new AuctionView(terms.startPrice(), terms.reservePrice(),
                    terms.buyNowPrice(), terms.minimumIncrement(), terms.endsAt());
        }
    }

    public record ImageDto(UUID id, String previewUrl, boolean primary, Integer width, Integer height) {

        static ImageDto from(ImageView image) {
            return new ImageDto(image.id(), image.previewUrl(), image.primary(), image.width(), image.height());
        }
    }
}
