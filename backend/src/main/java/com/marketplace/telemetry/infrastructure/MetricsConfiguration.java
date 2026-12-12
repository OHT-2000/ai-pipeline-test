package com.marketplace.telemetry.infrastructure;

import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AC-134: the registry is declared here because the auto-configuration picks a simple registry
 * instead, which leaves the scrape endpoint unmapped.
 */
@Configuration
public class MetricsConfiguration {

    @Bean
    public PrometheusMeterRegistry meterRegistry() {
        return new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
    }
}
