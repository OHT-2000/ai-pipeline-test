package com.marketplace.trading.application;

import com.marketplace.trading.domain.AuctionState;
import com.marketplace.trading.domain.BidPolicy;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** FR-705…FR-708: close every due auction exactly once and hand the winner to the order flow. */
@Service
public class CloseDueAuctions {

    private static final int BATCH = 50;

    private final AuctionRepository auctions;
    private final OrderPort orders;
    private final Clock clock;
    private final JobRunRepository jobRuns;

    public CloseDueAuctions(AuctionRepository auctions, OrderPort orders, Clock clock,
                            JobRunRepository jobRuns) {
        this.auctions = auctions;
        this.orders = orders;
        this.clock = clock;
        this.jobRuns = jobRuns;
    }

    public JobResult run() {
        Long runId = jobRuns.start("close-due-auctions");
        int claimed = 0;
        int failed = 0;
        for (UUID listingId : auctions.dueListingIds(BATCH)) {
            claimed++;
            try {
                closeOne(listingId);
            } catch (RuntimeException failure) {
                failed++;
            }
        }
        jobRuns.finish(runId, claimed, failed);
        return new JobResult(claimed, failed);
    }

    /** Each auction closes in its own transaction; the guarded update makes a second run a no-op. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void closeOne(UUID listingId) {
        Instant now = clock.instant();
        Optional<AuctionState> found = auctions.lockDue(listingId);
        if (found.isEmpty()) {
            return;
        }
        AuctionState auction = found.get();
        if (!"OPEN".equals(auction.auctionStatus()) || auction.endsAt().isAfter(now)) {
            return;
        }
        if (!"ACTIVE".equals(auction.listingStatus())) {
            auctions.markAllBids(listingId, "ACTIVE", "LOST");
            auctions.closeUnsold(listingId);
            return;
        }
        Long high = auction.currentHighMinor();
        if (BidPolicy.reserveMet(high, auction.reserveMinor()) && auction.currentHighBidId() != null) {
            auctions.markBid(listingId, auction.currentHighBidId(), "WON");
            auctions.markAllBids(listingId, "ACTIVE", "LOST");
            auctions.closeSold(listingId, auction.currentHighBidId());
            UUID winner = auctions.winnerOf(listingId);
            if (winner != null && !auctions.orderExists(listingId)) {
                orders.createForSale(listingId, winner, high, auction.currency());
            }
        } else {
            auctions.markAllBids(listingId, "ACTIVE", "LOST");
            auctions.closeUnsold(listingId);
        }
    }

    public record JobResult(int claimed, int failed) {
    }

    public interface JobRunRepository {
        Long start(String jobName);

        void finish(Long runId, int claimed, int failed);

        List<UUID> recent();
    }
}
