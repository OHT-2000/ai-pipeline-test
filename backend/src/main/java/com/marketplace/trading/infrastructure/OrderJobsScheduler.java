package com.marketplace.trading.infrastructure;

import com.marketplace.trading.application.AutoCompleteOrders;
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

    public OrderJobsScheduler(ExpireOrders expireOrders, AutoCompleteOrders autoCompleteOrders) {
        this.expireOrders = expireOrders;
        this.autoCompleteOrders = autoCompleteOrders;
    }

    @Scheduled(fixedDelayString = "${app.orders.job-interval-ms:60000}")
    public void tick() {
        expireOrders.run();
        autoCompleteOrders.run();
    }
}
