package com.marketplace.trading.infrastructure;

import com.marketplace.trading.application.CloseDueAuctions;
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

    public AuctionCloseScheduler(CloseDueAuctions closeDueAuctions) {
        this.closeDueAuctions = closeDueAuctions;
    }

    @Scheduled(fixedDelayString = "${app.auction.close-interval-ms:30000}")
    public void tick() {
        CloseDueAuctions.JobResult result = closeDueAuctions.run();
        if (result.claimed() > 0) {
            LOG.info("Closed {} auctions with {} failures", result.claimed(), result.failed());
        }
    }
}
