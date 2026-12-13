package com.marketplace.banner.infrastructure;

import com.marketplace.banner.application.BannerRepository;
import com.marketplace.banner.domain.Banner;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBannerRepository implements BannerRepository {

    private static final String COLUMNS = """
            id, title, media_id, image_url, alt_text, target_url, slot, starts_at, ends_at, active, version,
            created_at, deleted_at
            """;

    private final JdbcTemplate jdbc;

    public JdbcBannerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID insert(Banner banner, UUID createdBy) {
        return jdbc.queryForObject("""
                insert into banner (id, title, media_id, image_url, alt_text, target_url, slot, starts_at,
                    ends_at, active, version, created_at, created_by)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                returning id
                """, UUID.class, banner.id(), banner.title(), banner.mediaId(), banner.imageUrl(),
                banner.altText(), banner.targetUrl(), banner.slot(), Timestamp.from(banner.startsAt()),
                Timestamp.from(banner.endsAt()), banner.active(), banner.version(),
                Timestamp.from(banner.createdAt()), createdBy);
    }

    @Override
    public Optional<Banner> find(UUID id) {
        return jdbc.query("select " + COLUMNS + " from banner where id = ?",
                (rs, rowNum) -> map(rs), id).stream().findFirst();
    }

    @Override
    public Optional<Banner> findForUpdate(UUID id) {
        return jdbc.query("select " + COLUMNS + " from banner where id = ? for update",
                (rs, rowNum) -> map(rs), id).stream().findFirst();
    }

    @Override
    public boolean update(Banner banner, int expectedVersion) {
        return jdbc.update("""
                update banner set title = ?, media_id = ?, image_url = ?, alt_text = ?, target_url = ?, slot = ?,
                    starts_at = ?, ends_at = ?, active = ?, version = version + 1
                where id = ? and version = ? and deleted_at is null
                """, banner.title(), banner.mediaId(), banner.imageUrl(), banner.altText(), banner.targetUrl(),
                banner.slot(), Timestamp.from(banner.startsAt()), Timestamp.from(banner.endsAt()), banner.active(),
                banner.id(), expectedVersion) == 1;
    }

    @Override
    public void softDelete(UUID id) {
        jdbc.update("update banner set deleted_at = now(), active = false where id = ?", id);
    }

    @Override
    public List<Banner> listAdmin(Boolean active, int offset, int limit) {
        String filter = active == null ? "" : " and active = ?";
        Object[] args = active == null ? new Object[] {limit, offset}
                : new Object[] {active, limit, offset};
        return jdbc.query("select " + COLUMNS + " from banner where deleted_at is null" + filter
                + " order by created_at desc limit ? offset ?", (rs, rowNum) -> map(rs), args);
    }

    @Override
    public long countAdmin(Boolean active) {
        Long count = active == null
                ? jdbc.queryForObject("select count(*) from banner where deleted_at is null", Long.class)
                : jdbc.queryForObject("select count(*) from banner where deleted_at is null and active = ?",
                        Long.class, active);
        return count == null ? 0 : count;
    }

    @Override
    public Optional<Banner> serveFor(String slot, Instant now) {
        return jdbc.query("select " + COLUMNS + " from banner where slot = ? and deleted_at is null and active "
                        + "and starts_at <= ? and ends_at > ? order by starts_at desc limit 1",
                (rs, rowNum) -> map(rs), slot, Timestamp.from(now), Timestamp.from(now)).stream().findFirst();
    }

    @Override
    public void countImpression(UUID bannerId, LocalDate day) {
        jdbc.update("""
                insert into banner_daily_stat (banner_id, day, impressions) values (?, ?, 1)
                on conflict (banner_id, day) do update set impressions = banner_daily_stat.impressions + 1
                """, bannerId, Date.valueOf(day));
    }

    @Override
    public void countClick(UUID bannerId, LocalDate day) {
        jdbc.update("""
                insert into banner_daily_stat (banner_id, day, clicks) values (?, ?, 1)
                on conflict (banner_id, day) do update set clicks = banner_daily_stat.clicks + 1
                """, bannerId, Date.valueOf(day));
    }

    @Override
    public List<StatRow> stats(UUID bannerId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                select day, impressions, clicks from banner_daily_stat
                where banner_id = ? and day between ? and ? order by day
                """, (rs, rowNum) -> new StatRow(rs.getDate("day").toLocalDate(), rs.getInt("impressions"),
                rs.getInt("clicks")), bannerId, Date.valueOf(from), Date.valueOf(to));
    }

    private static Banner map(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp deleted = rs.getTimestamp("deleted_at");
        return new Banner(rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getObject("media_id", UUID.class), rs.getString("image_url"), rs.getString("alt_text"),
                rs.getString("target_url"), rs.getString("slot"), rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at").toInstant(), rs.getBoolean("active"), rs.getInt("version"),
                rs.getTimestamp("created_at").toInstant(), deleted == null ? null : deleted.toInstant());
    }
}
