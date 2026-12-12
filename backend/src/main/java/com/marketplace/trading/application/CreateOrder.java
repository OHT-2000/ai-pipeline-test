package com.marketplace.trading.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.trading.domain.ListingTerms;
import com.marketplace.trading.domain.Order;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-801: a buy-now on a fixed-price listing becomes an order awaiting payment. */
@Service
public class CreateOrder {

    private final OrderRepository orders;
    private final Clock clock;

    public CreateOrder(OrderRepository orders, Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional
    public Result<OrderView> handle(UUID listingId, AuthenticatedUser buyer) {
        Optional<ListingTerms> found = orders.lockListing(listingId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        ListingTerms terms = found.get();
        if (terms.sellerId().equals(buyer.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_PURCHASE, "You cannot buy your own listing"));
        }
        if (orders.orderExistsForListing(listingId) || "SOLD".equals(terms.status())) {
            return Result.err(DomainError.of(ErrorCodes.ALREADY_SOLD, "This listing already has an order"));
        }
        if (!"ACTIVE".equals(terms.status())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        if (!terms.fixedPrice()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Auctions are bought with buy-now, not with an order"));
        }
        if (terms.priceMinor() == null || terms.currency() == null) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "The listing has no price"));
        }
        UUID id = orders.insert(listingId, buyer.id(), terms.sellerId(), "BUY_NOW", terms.priceMinor(), 0L,
                terms.currency(), clock.instant().plus(48, ChronoUnit.HOURS));
        orders.setListingStatus(listingId, "SOLD");
        Order order = orders.findById(id).orElseThrow();
        return Result.ok(OrderView.from(order, buyer.id(), null));
    }
}
