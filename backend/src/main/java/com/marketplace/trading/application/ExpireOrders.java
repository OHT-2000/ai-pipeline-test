package com.marketplace.trading.application;

import com.marketplace.trading.application.CloseDueAuctions.JobRunRepository;
import com.marketplace.trading.domain.Order;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** FR-806: an unpaid order past its window expires once and releases the listing. */
@Service
public class ExpireOrders {

    private static final int BATCH = 50;

    private final OrderRepository orders;
    private final Clock clock;
    private final JobRunRepository jobRuns;

    public ExpireOrders(OrderRepository orders, Clock clock, JobRunRepository jobRuns) {
        this.orders = orders;
        this.clock = clock;
        this.jobRuns = jobRuns;
    }

    public CloseDueAuctions.JobResult run() {
        Long runId = jobRuns.start("expire-orders");
        int claimed = 0;
        int failed = 0;
        List<UUID> due = orders.dueForExpiry(clock.instant(), BATCH);
        for (UUID orderId : due) {
            claimed++;
            try {
                expireOne(orderId);
            } catch (RuntimeException failure) {
                failed++;
            }
        }
        jobRuns.finish(runId, claimed, failed);
        return new CloseDueAuctions.JobResult(claimed, failed);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void expireOne(UUID orderId) {
        Optional<Order> found = orders.lockById(orderId);
        if (found.isEmpty() || !found.get().dueAt(clock.instant())) {
            return;
        }
        Order order = found.get();
        orders.markExpired(order.id());
        orders.setListingStatus(order.listingId(),
                "AUCTION".equals(order.listingSaleMode()) ? "EXPIRED" : "ACTIVE");
    }
}
