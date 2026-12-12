package com.marketplace.privacy.infrastructure;

import com.marketplace.privacy.application.PrivacyJobs;
import com.marketplace.privacy.application.PrivacyViews;
import com.marketplace.telemetry.application.JobRunRecorder;
import java.time.Clock;
import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** FR-1306 and FR-1308: anonymization and retention run on their own clock. */
@Component
@ConditionalOnProperty(name = "app.privacy.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class PrivacyScheduler {

    private final PrivacyJobs jobs;
    private final JobRunRecorder jobRuns;
    private final Clock clock;

    public PrivacyScheduler(PrivacyJobs jobs, JobRunRecorder jobRuns, Clock clock) {
        this.jobs = jobs;
        this.jobRuns = jobRuns;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.privacy.interval-ms:3600000}")
    public void tick() {
        Instant startedAt = clock.instant();
        PrivacyViews.JobResult anonymized = jobs.anonymizeDue();
        jobRuns.record("privacy-anonymize", startedAt, anonymized.processed(), anonymized.failed());
        PrivacyViews.JobResult purged = jobs.runRetention();
        jobRuns.record("privacy-retention", startedAt, purged.processed(), purged.failed());
    }
}
