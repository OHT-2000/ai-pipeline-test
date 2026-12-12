package com.marketplace.trading.application;

import com.marketplace.trading.application.CloseDueAuctions.JobRunRepository;
import com.marketplace.trading.domain.Order;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** FR-807: fourteen days after payment the order completes without the buyer. */
@Service
public class AutoCompleteOrders {

    private static final int BATCH = 50;

    private final OrderRepository orders;
    private final Clock clock;
    private final JobRunRepository jobRuns;

    public AutoCompleteOrders(OrderRepository orders, Clock clock, JobRunRepository jobRuns) {
        this.orders = orders;
        this.clock = clock;
        this.jobRuns = jobRuns;
    }

    public CloseDueAuctions.JobResult run() {
        Long runId = jobRuns.start("auto-complete-orders");
        int claimed = 0;
        int failed = 0;
        List<UUID> due = orders.dueForCompletion(clock.instant().minus(14, ChronoUnit.DAYS), BATCH);
        for (UUID orderId : due) {
            claimed++;
            try {
                completeOne(orderId);
            } catch (RuntimeException failure) {
                failed++;
            }
        }
        jobRuns.finish(runId, claimed, failed);
        return new CloseDueAuctions.JobResult(claimed, failed);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeOne(UUID orderId) {
        Optional<Order> found = orders.lockById(orderId);
        if (found.isEmpty() || !found.get().completableAt(clock.instant().minus(14, ChronoUnit.DAYS))) {
            return;
        }
        orders.markCompleted(orderId, clock.instant());
    }
}
