package com.marketplace.trading.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.trading.domain.Order;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-804 and RULE-804: a deterministic capture that writes payment, order state and ledger together. */
@Service
public class PayOrder {

    private final OrderRepository orders;
    private final PaymentGateway gateway;
    private final Clock clock;

    public PayOrder(OrderRepository orders, PaymentGateway gateway, Clock clock) {
        this.orders = orders;
        this.gateway = gateway;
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
            return Result.err(DomainError.of(ErrorCodes.FORBIDDEN, "Only the buyer can pay this order"));
        }
        if (order.status().paidOrLater()) {
            return Result.ok(OrderView.from(order, buyer.id(), orders.contactOf(order.sellerId()).orElse(null)));
        }
        Instant now = clock.instant();
        if (!order.status().payable() || !order.paymentDueAt().isAfter(now)) {
            return Result.err(DomainError.of(ErrorCodes.PAYMENT_WINDOW_CLOSED,
                    "The payment window for this order has closed"));
        }
        String reference = gateway.capture(order.id(), order.totalMinor(), order.currency());
        orders.recordPayment(order.id(), reference, order.totalMinor(), order.currency());
        orders.writeLedger(order.id(), "BUYER", "DEBIT", order.totalMinor(), order.currency(), "Purchase");
        orders.writeLedger(order.id(), "SELLER", "CREDIT", order.itemPriceMinor(), order.currency(), "Sale");
        if (order.feeMinor() > 0) {
            orders.writeLedger(order.id(), "PLATFORM", "CREDIT", order.feeMinor(), order.currency(), "Fee");
        }
        orders.markPaid(order.id(), now);
        if (orders.ledgerBalance(order.id()) != 0) {
            throw new IllegalStateException("Ledger does not balance for order " + order.id());
        }
        Order paid = orders.findById(order.id()).orElseThrow();
        return Result.ok(OrderView.from(paid, buyer.id(), orders.contactOf(paid.sellerId()).orElse(null)));
    }
}
