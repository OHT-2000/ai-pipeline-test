package com.marketplace.catalog.api;

import com.marketplace.catalog.domain.AuctionSummary;
import com.marketplace.catalog.domain.CategorySummary;
import com.marketplace.catalog.domain.ListingCard;
import com.marketplace.catalog.domain.ListingDetail;
import com.marketplace.catalog.domain.SellerSummary;
import com.marketplace.platform.money.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Flattens the card and its detail so the response matches contracts/api-v1.md §7. */
public record ListingDetailView(UUID id, String title, String status, String primaryImageUrl,
                                String saleMode, Money price,
                                Money currentHighBid, int bidCount, Instant endsAt, long timeRemainingSeconds,
                                boolean reserveMet, SellerSummary seller, CategorySummary category,
                                String description, String condition, List<String> images,
                                AuctionSummary auction, boolean canBid, boolean canBuyNow) {

    public static ListingDetailView from(ListingDetail detail) {
        ListingCard card = detail.card();
        return new ListingDetailView(card.id(), card.title(), detail.status(), card.primaryImageUrl(),
                card.saleMode(),
                card.price(), card.currentHighBid(), card.bidCount(), card.endsAt(), card.timeRemainingSeconds(),
                card.reserveMet(), card.seller(), card.category(), detail.description(), detail.condition(),
                detail.images(), detail.auction(), detail.canBid(), detail.canBuyNow());
    }
}
