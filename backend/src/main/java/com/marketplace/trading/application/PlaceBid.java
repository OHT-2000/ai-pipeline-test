package com.marketplace.trading.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.money.Money;
import com.marketplace.trading.domain.AuctionState;
import com.marketplace.trading.domain.BidPolicy;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-701…FR-703: validate, lock, insert, outbid the previous high bid, update the counters. */
@Service
public class PlaceBid {

    private final AuctionRepository auctions;
    private final Clock clock;

    public PlaceBid(AuctionRepository auctions, Clock clock) {
        this.auctions = auctions;
        this.clock = clock;
    }

    @Transactional
    public Result<BidAccepted> handle(UUID listingId, AuthenticatedUser bidder, long amountMinor,
                                      String currency) {
        if (amountMinor <= 0) {
            return Result.err(DomainError.validation("The bid amount must be positive", java.util.List.of()));
        }
        auctions.ensureAuction(listingId);
        Optional<AuctionState> found = auctions.lockByListingId(listingId);
        if (found.isEmpty()) {
            return Result.err(auctions.listingExists(listingId)
                    ? DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "This listing is not an auction")
                    : DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        AuctionState auction = found.get();
        if (List.of("DRAFT", "SUSPENDED", "ARCHIVED", "EXPIRED").contains(auction.listingStatus())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        if (auction.sellerId().equals(bidder.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_BIDDING, "You cannot bid on your own listing"));
        }
        if (!auction.open(clock.instant())) {
            return Result.err(DomainError.of(ErrorCodes.AUCTION_CLOSED, "This auction is no longer open"));
        }
        if (!auction.currency().equals(currency)) {
            return Result.err(DomainError.validation("The bid currency must be " + auction.currency(),
                    java.util.List.of()));
        }
        BidPolicy.Decision decision = BidPolicy.decide(amountMinor, auction.currentHighMinor(),
                auction.startPriceMinor(), auction.incrementMinor());
        if (decision.outcome() == BidPolicy.Outcome.OUTBID) {
            return Result.err(DomainError.withMeta(ErrorCodes.BID_OUTBID,
                    "Another bid already reached that amount",
                    Map.of("currentHighAmountMinor", decision.currentHighMinor())));
        }
        if (decision.outcome() == BidPolicy.Outcome.TOO_LOW) {
            return Result.err(DomainError.withMeta(ErrorCodes.BID_TOO_LOW,
                    "The bid must be at least " + decision.minimumAcceptableMinor(),
                    Map.of("minimumAcceptableAmountMinor", decision.minimumAcceptableMinor())));
        }
        UUID bidId;
        try {
            // The partial unique index allows a single ACTIVE bid, so the previous one steps down first;
            // a failed insert rolls the whole transaction back and the previous bid stays ACTIVE.
            auctions.outbidActiveBids(listingId, null);
            bidId = auctions.insertActiveBid(listingId, bidder.id(), amountMinor, currency);
        } catch (DuplicateKeyException race) {
            return Result.err(DomainError.withMeta(ErrorCodes.BID_OUTBID,
                    "Another bid already reached that amount",
                    Map.of("currentHighAmountMinor",
                            auction.currentHighMinor() == null ? Long.valueOf(0) : auction.currentHighMinor())));
        }
        auctions.recordHighBid(listingId, bidId);
        long minimumNext = BidPolicy.minimumNextBid(amountMinor, auction.startPriceMinor(), auction.incrementMinor());
        return Result.ok(new BidAccepted(bidId, new Money(amountMinor, currency), "ACTIVE", clock.instant(),
                new Money(amountMinor, currency), auction.bidCount() + 1, new Money(minimumNext, currency)));
    }
}
