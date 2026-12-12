package com.marketplace.trading.infrastructure;

import com.marketplace.telemetry.application.JobRunRecorder;
import com.marketplace.trading.application.CloseDueAuctions;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** ADR-006: a tick closes every overdue auction; a failed run is retried on the next tick. */
@Component
@ConditionalOnProperty(name = "app.auction.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class AuctionCloseScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(AuctionCloseScheduler.class);

    private final CloseDueAuctions closeDueAuctions;
    private final JobRunRecorder jobRuns;
    private final Clock clock;

    public AuctionCloseScheduler(CloseDueAuctions closeDueAuctions, JobRunRecorder jobRuns, Clock clock) {
        this.closeDueAuctions = closeDueAuctions;
        this.jobRuns = jobRuns;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.auction.close-interval-ms:30000}")
    public void tick() {
        java.time.Instant startedAt = clock.instant();
        CloseDueAuctions.JobResult result = closeDueAuctions.run();
        jobRuns.record("auction-close", startedAt, result.claimed(), result.failed());
        if (result.claimed() > 0) {
            LOG.info("Closed {} auctions with {} failures", result.claimed(), result.failed());
        }
    }
}
