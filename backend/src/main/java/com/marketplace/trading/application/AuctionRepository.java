package com.marketplace.trading.application;

import com.marketplace.trading.domain.AuctionState;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuctionRepository {

    /** Creates the auction row from the listing terms on first use, so publish stays untouched. */
    void ensureAuction(UUID listingId);

    /** Locks the auction row for the duration of the transaction (RULE-709). */
    Optional<AuctionState> lockByListingId(UUID listingId);

    UUID insertActiveBid(UUID listingId, UUID bidderId, long amountMinor, String currency);

    void outbidActiveBids(UUID listingId, UUID exceptBidId);

    void recordHighBid(UUID listingId, UUID bidId);

    List<UUID> dueListingIds(int limit);

    Optional<AuctionState> lockDue(UUID listingId);

    void closeSold(UUID listingId, UUID winningBidId);

    void closeUnsold(UUID listingId);

    void markAllBids(UUID listingId, String fromStatus, String toStatus);

    void markBid(UUID listingId, UUID bidId, String status);

    long countBids(UUID listingId);

    boolean listingExists(UUID listingId);

    boolean orderExists(UUID listingId);

    UUID winnerOf(UUID listingId);
}
