package com.marketplace.telemetry.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import org.springframework.stereotype.Service;

/** FR-1201…FR-1203: counts are derived from the source tables, so a replay cannot double count. */
@Service
public class TelemetryService {

    public record Point(LocalDate date, long value) {
    }

    public record Series(String name, List<Point> points) {
    }

    public record MetricsResponse(LocalDate from, LocalDate to, List<Series> metrics) {
    }

    public record AuditView(UUID id, UUID actorId, String actorName, String action, String targetType,
                            UUID targetId, String reasonCode, String notes, java.time.Instant createdAt) {
    }

    private final TelemetryRepository repo;
    private final Clock clock;

    public TelemetryService(TelemetryRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    public MetricsResponse metrics(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now(clock) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        List<Series> series = new ArrayList<>();
        add(series, "registrations_total", start, end, repo::registrations);
        add(series, "listings_published_total", start, end, repo::listingsPublished);
        add(series, "bids_accepted_total", start, end, repo::bidsAccepted);
        add(series, "orders_paid_total", start, end, repo::ordersPaid);
        add(series, "banner_impressions_total", start, end, repo::bannerImpressions);
        add(series, "banner_clicks_total", start, end, repo::bannerClicks);
        return new MetricsResponse(start, end, series);
    }

    /** AC-132: a series carries a name, dates and integers and nothing that could identify anyone. */
    private void add(List<Series> series, String name, LocalDate from, LocalDate to,
                     BiFunction<LocalDate, LocalDate, List<TelemetryRepository.DayCount>> query) {
        Map<LocalDate, Long> counts = new java.util.HashMap<>();
        for (TelemetryRepository.DayCount row : query.apply(from, to)) {
            counts.put(row.day(), row.value());
        }
        List<Point> points = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            points.add(new Point(day, counts.getOrDefault(day, 0L)));
        }
        series.add(new Series(name, points));
    }

    public List<AuditView> audit(String targetType, UUID targetId, UUID actorId, int offset, int limit) {
        return repo.audit(targetType, targetId, actorId, offset, limit).stream()
                .map(entry -> new AuditView(entry.id(), entry.actorId(), entry.actorName(), entry.action(),
                        entry.targetType(), entry.targetId(), entry.reasonCode(), entry.notes(),
                        entry.createdAt()))
                .toList();
    }

    public long countAudit(String targetType, UUID targetId, UUID actorId) {
        return repo.countAudit(targetType, targetId, actorId);
    }
}
