package com.marketplace.telemetry.application;

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** AC-135: every tick leaves a row, so a scheduler that stops running is visible. */
@Component
public class JobRunRecorder {

    private static final Logger LOG = LoggerFactory.getLogger(JobRunRecorder.class);

    private final TelemetryRepository repo;
    private final Clock clock;

    public JobRunRecorder(TelemetryRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    public void record(String jobName, Instant startedAt, int claimed, int failed) {
        try {
            repo.recordJobRun(jobName, startedAt, clock.instant(), claimed, failed);
        } catch (RuntimeException e) {
            LOG.warn("Could not record the run of {}", jobName);
        }
    }
}
