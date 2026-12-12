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

/** FR-807: the buyer confirms receipt; a repeated confirmation returns the same state. */
@Service
public class ConfirmReceipt {

    private final OrderRepository orders;
    private final Clock clock;

    public ConfirmReceipt(OrderRepository orders, Clock clock) {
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
            return Result.err(DomainError.of(ErrorCodes.FORBIDDEN, "Only the buyer can confirm receipt"));
        }
        if (order.status() == com.marketplace.trading.domain.OrderStatus.COMPLETED) {
            return Result.ok(OrderView.from(order, buyer.id(), orders.contactOf(order.sellerId()).orElse(null)));
        }
        if (order.status() != com.marketplace.trading.domain.OrderStatus.PAID) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Only a paid order can be completed"));
        }
        orders.markCompleted(order.id(), clock.instant());
        Order completed = orders.findById(order.id()).orElseThrow();
        return Result.ok(OrderView.from(completed, buyer.id(),
                orders.contactOf(completed.sellerId()).orElse(null)));
    }
}
