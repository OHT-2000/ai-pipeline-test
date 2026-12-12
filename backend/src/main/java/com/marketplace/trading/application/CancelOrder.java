package com.marketplace.trading.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.trading.domain.Order;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-805: the buyer may withdraw before paying, and the listing returns to the market. */
@Service
public class CancelOrder {

    private final OrderRepository orders;
    private final Clock clock;

    public CancelOrder(OrderRepository orders, Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional
    public Result<OrderView> handle(UUID orderId, AuthenticatedUser buyer) {
        Optional<Order> found = orders.lockById(orderId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The order does not exist"));
        }
        Order order = found.get();
        if (!order.buyerId().equals(buyer.id())) {
            return Result.err(DomainError.of(ErrorCodes.FORBIDDEN, "Only the buyer can cancel this order"));
        }
        if (!order.status().payable()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Only an order awaiting payment can be cancelled"));
        }
        orders.markCancelled(order.id(), clock.instant());
        orders.setListingStatus(order.listingId(), "AUCTION".equals(order.listingSaleMode()) ? "EXPIRED" : "ACTIVE");
        Order cancelled = orders.findById(order.id()).orElseThrow();
        return Result.ok(OrderView.from(cancelled, buyer.id(), null));
    }
}
