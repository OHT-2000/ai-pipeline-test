package com.marketplace.telemetry.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface TelemetryRepository {

    record DayCount(LocalDate day, long value) {
    }

    record AuditEntry(UUID id, UUID actorId, String actorName, String action, String targetType, UUID targetId,
                      String reasonCode, String notes, Instant createdAt) {
    }

    List<DayCount> registrations(LocalDate from, LocalDate to);

    List<DayCount> listingsPublished(LocalDate from, LocalDate to);

    List<DayCount> bidsAccepted(LocalDate from, LocalDate to);

    List<DayCount> ordersPaid(LocalDate from, LocalDate to);

    List<DayCount> bannerImpressions(LocalDate from, LocalDate to);

    List<DayCount> bannerClicks(LocalDate from, LocalDate to);

    List<AuditEntry> audit(String targetType, UUID targetId, UUID actorId, int offset, int limit);

    long countAudit(String targetType, UUID targetId, UUID actorId);

    void recordJobRun(String jobName, Instant startedAt, Instant finishedAt, int claimed, int failed);

    long countJobRuns(String jobName);
}
