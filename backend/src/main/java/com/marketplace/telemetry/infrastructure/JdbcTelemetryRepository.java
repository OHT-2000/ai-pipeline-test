package com.marketplace.telemetry.infrastructure;

import com.marketplace.telemetry.application.TelemetryRepository;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTelemetryRepository implements TelemetryRepository {

    private final JdbcTemplate jdbc;

    public JdbcTelemetryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<DayCount> registrations(LocalDate from, LocalDate to) {
        return count("select created_at::date as day, count(*) as value from app_user "
                + "where created_at >= ? and created_at < ? group by 1 order by 1", from, to);
    }

    @Override
    public List<DayCount> listingsPublished(LocalDate from, LocalDate to) {
        return count("select published_at::date as day, count(*) as value from listing "
                + "where published_at is not null and published_at >= ? and published_at < ? "
                + "group by 1 order by 1", from, to);
    }

    @Override
    public List<DayCount> bidsAccepted(LocalDate from, LocalDate to) {
        return count("select placed_at::date as day, count(*) as value from bid "
                + "where placed_at >= ? and placed_at < ? group by 1 order by 1", from, to);
    }

    @Override
    public List<DayCount> ordersPaid(LocalDate from, LocalDate to) {
        return count("select paid_at::date as day, count(*) as value from marketplace_order "
                + "where paid_at is not null and paid_at >= ? and paid_at < ? group by 1 order by 1", from, to);
    }

    @Override
    public List<DayCount> bannerImpressions(LocalDate from, LocalDate to) {
        return count("select day, sum(impressions) as value from banner_daily_stat "
                + "where day between ? and ? group by day order by day", from, to);
    }

    @Override
    public List<DayCount> bannerClicks(LocalDate from, LocalDate to) {
        return count("select day, sum(clicks) as value from banner_daily_stat "
                + "where day between ? and ? group by day order by day", from, to);
    }

    private List<DayCount> count(String sql, LocalDate from, LocalDate to) {
        boolean inclusive = sql.contains("between ?");
        Object upper = inclusive ? Date.valueOf(to) : Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(
                java.time.ZoneOffset.UTC));
        return jdbc.query(sql, (rs, rowNum) -> new DayCount(rs.getDate("day").toLocalDate(),
                rs.getLong("value")), Date.valueOf(from), upper);
    }

    @Override
    public List<AuditEntry> audit(String targetType, UUID targetId, UUID actorId, int offset, int limit) {
        return jdbc.query("""
                select a.id, a.actor_id, u.display_name, a.action, a.target_type, a.target_id,
                       a.reason_code, a.notes, a.created_at
                from moderation_action a join app_user u on u.id = a.actor_id
                where (?::text is null or a.target_type = ?)
                  and (?::uuid is null or a.target_id = ?)
                  and (?::uuid is null or a.actor_id = ?)
                order by a.created_at desc limit ? offset ?
                """, (rs, rowNum) -> new AuditEntry(rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class), rs.getString("display_name"), rs.getString("action"),
                rs.getString("target_type"), rs.getObject("target_id", UUID.class),
                rs.getString("reason_code"), rs.getString("notes"),
                rs.getTimestamp("created_at").toInstant()),
                targetType, targetType, targetId, targetId, actorId, actorId, limit, offset);
    }

    @Override
    public long countAudit(String targetType, UUID targetId, UUID actorId) {
        Long count = jdbc.queryForObject("""
                select count(*) from moderation_action a
                where (?::text is null or a.target_type = ?)
                  and (?::uuid is null or a.target_id = ?)
                  and (?::uuid is null or a.actor_id = ?)
                """, Long.class, targetType, targetType, targetId, targetId, actorId, actorId);
        return count == null ? 0 : count;
    }

    @Override
    public void recordJobRun(String jobName, Instant startedAt, Instant finishedAt, int claimed, int failed) {
        jdbc.update("""
                insert into scheduled_job_run (job_name, started_at, finished_at, claimed_count, failed_count)
                values (?, ?, ?, ?, ?)
                """, jobName, Timestamp.from(startedAt), Timestamp.from(finishedAt), claimed, failed);
    }

    @Override
    public long countJobRuns(String jobName) {
        Long count = jdbc.queryForObject("select count(*) from scheduled_job_run where job_name = ?",
                Long.class, jobName);
        return count == null ? 0 : count;
    }
}
