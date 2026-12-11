package com.marketplace.trading.domain;

import java.time.Instant;
import java.util.UUID;

/** The auction row as the bid engine needs it. */
public record AuctionState(UUID listingId, UUID sellerId, String listingStatus, String auctionStatus,
                           long startPriceMinor, Long reserveMinor, Long buyNowMinor, long incrementMinor,
                           String currency, Instant endsAt, UUID currentHighBidId, Long currentHighMinor,
                           int bidCount) {

    public boolean open(Instant now) {
        return "OPEN".equals(auctionStatus) && "ACTIVE".equals(listingStatus) && now.isBefore(endsAt);
    }
}
