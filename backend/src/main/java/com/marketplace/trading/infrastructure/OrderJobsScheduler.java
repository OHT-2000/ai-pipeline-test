package com.marketplace.trading.infrastructure;

import com.marketplace.telemetry.application.JobRunRecorder;
import com.marketplace.trading.application.CloseDueAuctions;
import com.marketplace.trading.application.AutoCompleteOrders;
import java.time.Clock;
import com.marketplace.trading.application.ExpireOrders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** FR-806 and FR-807: unpaid orders expire and paid orders complete on a tick. */
@Component
@ConditionalOnProperty(name = "app.orders.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class OrderJobsScheduler {

    private final ExpireOrders expireOrders;
    private final AutoCompleteOrders autoCompleteOrders;
    private final JobRunRecorder jobRuns;
    private final Clock clock;

    public OrderJobsScheduler(ExpireOrders expireOrders, AutoCompleteOrders autoCompleteOrders,
                              JobRunRecorder jobRuns, Clock clock) {
        this.expireOrders = expireOrders;
        this.autoCompleteOrders = autoCompleteOrders;
        this.jobRuns = jobRuns;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.orders.job-interval-ms:60000}")
    public void tick() {
        java.time.Instant startedAt = clock.instant();
        CloseDueAuctions.JobResult expired = expireOrders.run();
        jobRuns.record("expire-orders", startedAt, expired.claimed(), expired.failed());
        CloseDueAuctions.JobResult completed = autoCompleteOrders.run();
        jobRuns.record("auto-complete-orders", startedAt, completed.claimed(), completed.failed());
    }
}
