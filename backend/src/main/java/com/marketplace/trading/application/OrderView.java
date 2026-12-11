package com.marketplace.trading.application;

import com.marketplace.platform.money.Money;
import com.marketplace.trading.domain.Order;
import java.time.Instant;
import java.util.UUID;

public record OrderView(UUID id, String status, String origin, UUID listingId, String listingTitle,
                        Party buyer, Party seller, Money itemPrice, Money fee, Money total,
                        Instant paymentDueAt, Instant paidAt, Instant completedAt, Instant createdAt,
                        ContactDetails counterpartyContact, PaymentView payment) {

    public record Party(UUID id, String displayName) {
    }

    public record PaymentView(String provider, String status, Instant capturedAt) {
    }

    public static OrderView from(Order order, UUID viewerId, ContactDetails counterparty) {
        ContactDetails gated = order.status().paidOrLater() ? counterparty : null;
        PaymentView payment = order.payment() == null ? null
                : new PaymentView(order.payment().provider(), order.payment().status(),
                        order.payment().capturedAt());
        return new OrderView(order.id(), order.status().name(), order.origin(), order.listingId(),
                order.listingTitle(), new Party(order.buyerId(), order.buyerName()),
                new Party(order.sellerId(), order.sellerName()),
                new Money(order.itemPriceMinor(), order.currency()),
                new Money(order.feeMinor(), order.currency()),
                new Money(order.totalMinor(), order.currency()), order.paymentDueAt(), order.paidAt(),
                order.completedAt(), order.createdAt(), gated, payment);
    }
}
