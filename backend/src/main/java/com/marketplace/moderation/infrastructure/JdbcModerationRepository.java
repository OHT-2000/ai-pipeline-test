package com.marketplace.moderation.infrastructure;

import com.marketplace.moderation.application.ModerationRepository;
import com.marketplace.moderation.domain.ModerationAction;
import com.marketplace.moderation.domain.Report;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcModerationRepository implements ModerationRepository {

    private static final String REPORT = """
            select r.id, r.listing_id, l.title, r.reporter_id, u.display_name as reporter_name,
                   r.reason_code, r.details, r.status, r.created_at, r.resolved_at, r.resolution_notes
            from report r
            join listing l on l.id = r.listing_id
            join app_user u on u.id = r.reporter_id
            """;

    private final JdbcTemplate jdbc;

    public JdbcModerationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ListingTarget> lockListing(UUID listingId) {
        return jdbc.query("select id, seller_id, status, sale_mode, auction_ends_at from listing "
                        + "where id = ? for update",
                (rs, rowNum) -> new ListingTarget(rs.getObject("id", UUID.class),
                        rs.getObject("seller_id", UUID.class), rs.getString("status"),
                        rs.getString("sale_mode"),
                        rs.getTimestamp("auction_ends_at") == null ? null
                                : rs.getTimestamp("auction_ends_at").toInstant()), listingId)
                .stream().findFirst();
    }

    @Override
    public boolean reportExists(UUID listingId, UUID reporterId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from report where listing_id = ? and reporter_id = ?)",
                Boolean.class, listingId, reporterId));
    }

    @Override
    public UUID insertReport(UUID listingId, UUID reporterId, String reasonCode, String details) {
        return jdbc.queryForObject("""
                insert into report (listing_id, reporter_id, reason_code, details) values (?, ?, ?, ?)
                returning id
                """, UUID.class, listingId, reporterId, reasonCode, details);
    }

    @Override
    public Optional<Report> findReport(UUID reportId) {
        return jdbc.query(REPORT + " where r.id = ?", (rs, rowNum) -> new Report(
                rs.getObject("id", UUID.class), rs.getObject("listing_id", UUID.class), rs.getString("title"),
                rs.getObject("reporter_id", UUID.class), rs.getString("reporter_name"),
                rs.getString("reason_code"), rs.getString("details"), rs.getString("status"),
                rs.getTimestamp("created_at").toInstant(), instant(rs.getTimestamp("resolved_at")),
                rs.getString("resolution_notes")), reportId).stream().findFirst();
    }

    @Override
    public void resolveReport(UUID reportId, String status, UUID resolvedBy, String notes, Instant at) {
        jdbc.update("update report set status = ?, resolved_by = ?, resolution_notes = ?, resolved_at = ? "
                + "where id = ? and status = 'OPEN'", status, resolvedBy, notes, Timestamp.from(at), reportId);
    }

    @Override
    public List<Report> listReports(String status, int offset, int limit) {
        String filter = status == null || status.isBlank() ? "" : " where r.status = ?";
        Object[] args = status == null || status.isBlank()
                ? new Object[] {limit, offset} : new Object[] {status, limit, offset};
        return jdbc.query(REPORT + filter + " order by r.created_at limit ? offset ?",
                (rs, rowNum) -> new Report(rs.getObject("id", UUID.class),
                        rs.getObject("listing_id", UUID.class), rs.getString("title"),
                        rs.getObject("reporter_id", UUID.class), rs.getString("reporter_name"),
                        rs.getString("reason_code"), rs.getString("details"), rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant(), instant(rs.getTimestamp("resolved_at")),
                        rs.getString("resolution_notes")), args);
    }

    @Override
    public long countReports(String status) {
        Long count = status == null || status.isBlank()
                ? jdbc.queryForObject("select count(*) from report", Long.class)
                : jdbc.queryForObject("select count(*) from report where status = ?", Long.class, status);
        return count == null ? 0 : count;
    }

    @Override
    public void setListingStatus(UUID listingId, String status) {
        jdbc.update("update listing set status = ?, updated_at = now() where id = ?", status, listingId);
    }

    @Override
    public Optional<UserTarget> lockUser(UUID userId) {
        return jdbc.query("""
                select u.id, u.status, exists(select 1 from user_role r
                    where r.user_id = u.id and r.role in ('MODERATOR', 'ADMIN')) as staff
                from app_user u where u.id = ? for update
                """, (rs, rowNum) -> new UserTarget(rs.getObject("id", UUID.class), rs.getString("status"),
                rs.getBoolean("staff")), userId).stream().findFirst();
    }

    @Override
    public void setUserStatus(UUID userId, String status) {
        jdbc.update("update app_user set status = ? where id = ?", status, userId);
    }

    @Override
    public void revokeRefreshTokens(UUID userId) {
        jdbc.update("update refresh_token set revoked_at = now() where user_id = ? and revoked_at is null",
                userId);
    }

    @Override
    public void recordAction(UUID actorId, String action, String targetType, UUID targetId, String reasonCode,
                             String notes) {
        jdbc.update("""
                insert into moderation_action (actor_id, action, target_type, target_id, reason_code, notes)
                values (?, ?, ?, ?, ?, ?)
                """, actorId, action, targetType, targetId, reasonCode, notes);
    }

    @Override
    public List<ModerationAction> listActions(String targetType, UUID targetId, int offset, int limit) {
        String where = " where (?::text is null or a.target_type = ?)"
                + " and (?::uuid is null or a.target_id = ?)";
        return jdbc.query("""
                select a.id, a.actor_id, u.display_name, a.action, a.target_type, a.target_id,
                       a.reason_code, a.notes, a.created_at
                from moderation_action a join app_user u on u.id = a.actor_id
                """ + where + " order by a.created_at desc limit ? offset ?",
                (rs, rowNum) -> new ModerationAction(rs.getObject("id", UUID.class),
                        rs.getObject("actor_id", UUID.class), rs.getString("display_name"),
                        rs.getString("action"), rs.getString("target_type"),
                        rs.getObject("target_id", UUID.class), rs.getString("reason_code"),
                        rs.getString("notes"), rs.getTimestamp("created_at").toInstant()),
                targetType, targetType, targetId, targetId, limit, offset);
    }

    @Override
    public long countActions(String targetType, UUID targetId) {
        Long count = jdbc.queryForObject("""
                select count(*) from moderation_action a
                where (?::text is null or a.target_type = ?) and (?::uuid is null or a.target_id = ?)
                """, Long.class, targetType, targetType, targetId, targetId);
        return count == null ? 0 : count;
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
