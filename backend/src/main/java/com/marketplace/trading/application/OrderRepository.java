package com.marketplace.trading.application;

import com.marketplace.trading.domain.ListingTerms;
import com.marketplace.trading.domain.Order;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

    Optional<ListingTerms> lockListing(UUID listingId);

    boolean orderExistsForListing(UUID listingId);

    UUID insert(UUID listingId, UUID buyerId, UUID sellerId, String origin, long itemPriceMinor,
                long feeMinor, String currency, Instant paymentDueAt);

    Optional<Order> lockById(UUID orderId);

    Optional<Order> findById(UUID orderId);

    void markPaid(UUID orderId, Instant paidAt);

    void markCompleted(UUID orderId, Instant completedAt);

    void markCancelled(UUID orderId, Instant cancelledAt);

    void markExpired(UUID orderId);

    void recordPayment(UUID orderId, String reference, long amountMinor, String currency);

    void writeLedger(UUID orderId, String account, String direction, long amountMinor, String currency,
                     String description);

    /** Credits minus debits; zero proves the ledger balances for one order. */
    long ledgerBalance(UUID orderId);

    void setListingStatus(UUID listingId, String status);

    List<Order> listFor(UUID userId, boolean asSeller, String status, int offset, int limit);

    long countFor(UUID userId, boolean asSeller, String status);

    Optional<ContactDetails> contactOf(UUID userId);

    List<UUID> dueForExpiry(Instant now, int limit);

    List<UUID> dueForCompletion(Instant threshold, int limit);
}
