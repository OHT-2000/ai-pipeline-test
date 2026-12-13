package com.marketplace.telemetry.api;

import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AC-134: the scrape path is served from the application registry. The actuator endpoint is not
 * mapped in every context and scrapes an empty registry where it is, which answered 200 with no
 * metrics.
 */
@RestController
public class PrometheusScrapeController {

    private final PrometheusMeterRegistry registry;

    public PrometheusScrapeController(PrometheusMeterRegistry registry) {
        this.registry = registry;
    }

    @GetMapping(value = "/actuator/prometheus", produces = "text/plain;version=0.0.4;charset=utf-8")
    public String scrape() {
        return registry.scrape();
    }
}
