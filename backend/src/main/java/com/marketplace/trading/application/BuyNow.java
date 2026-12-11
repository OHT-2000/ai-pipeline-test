package com.marketplace.trading.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.money.Money;
import com.marketplace.trading.domain.AuctionState;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-704 and AC-078: buy-now ends the auction immediately at the asking price. */
@Service
public class BuyNow {

    private final AuctionRepository auctions;
    private final OrderPort orders;
    private final Clock clock;

    public BuyNow(AuctionRepository auctions, OrderPort orders, Clock clock) {
        this.auctions = auctions;
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional
    public Result<SaleCompleted> handle(UUID listingId, AuthenticatedUser buyer) {
        auctions.ensureAuction(listingId);
        Optional<AuctionState> found = auctions.lockByListingId(listingId);
        if (found.isEmpty()) {
            return Result.err(auctions.listingExists(listingId)
                    ? DomainError.of(ErrorCodes.BUY_NOW_UNAVAILABLE, "Buy now is not offered on this listing")
                    : DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        AuctionState auction = found.get();
        if (List.of("DRAFT", "SUSPENDED", "ARCHIVED", "EXPIRED").contains(auction.listingStatus())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        if (auction.sellerId().equals(buyer.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_BIDDING, "You cannot buy your own listing"));
        }
        if (auction.buyNowMinor() == null) {
            return Result.err(DomainError.of(ErrorCodes.BUY_NOW_UNAVAILABLE, "This auction has no buy-now price"));
        }
        if (auctions.orderExists(listingId)) {
            return Result.err(DomainError.of(ErrorCodes.ALREADY_SOLD, "This listing already has an order"));
        }
        if (!auction.open(clock.instant())) {
            return Result.err(DomainError.of(ErrorCodes.AUCTION_CLOSED, "This auction is no longer open"));
        }
        UUID orderId = orders.createForSale(listingId, buyer.id(), auction.buyNowMinor(), auction.currency());
        auctions.closeSold(listingId, null);
        auctions.markAllBids(listingId, "ACTIVE", "OUTBID");
        return Result.ok(new SaleCompleted(orderId, listingId, new Money(auction.buyNowMinor(), auction.currency())));
    }
}
