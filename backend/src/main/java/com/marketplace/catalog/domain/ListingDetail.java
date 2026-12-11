package com.marketplace.catalog.domain;

import java.util.List;

public record ListingDetail(ListingCard card, String status, String description, String condition,
                            List<String> images,
                            AuctionSummary auction, boolean canBid, boolean canBuyNow) {
}
