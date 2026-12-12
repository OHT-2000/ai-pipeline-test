package com.marketplace.privacy.infrastructure;

import com.marketplace.privacy.application.PrivacyRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPrivacyRepository implements PrivacyRepository {

    private final JdbcTemplate jdbc;

    public JdbcPrivacyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID insertExport(UUID userId, byte[] archive, Instant expiresAt) {
        return jdbc.queryForObject("""
                insert into privacy_request (user_id, request_type, status, archive, archive_expires_at,
                    completed_at)
                values (?, 'EXPORT', 'COMPLETED', ?, ?, now()) returning id
                """, UUID.class, userId, archive, Timestamp.from(expiresAt));
    }

    @Override
    public UUID insertErasure(UUID userId, Instant graceEndsAt) {
        UUID id = jdbc.queryForObject("""
                insert into privacy_request (user_id, request_type, status, grace_ends_at)
                values (?, 'ERASURE', 'REQUESTED', ?) returning id
                """, UUID.class, userId, Timestamp.from(graceEndsAt));
        jdbc.update("update app_user set status = 'PENDING_DELETION', updated_at = now() where id = ?", userId);
        return id;
    }

    @Override
    public Optional<RequestRow> find(UUID id) {
        return jdbc.query("select * from privacy_request where id = ?", (rs, n) -> map(rs), id)
                .stream().findFirst();
    }

    @Override
    public Optional<RequestRow> openErasure(UUID userId) {
        return jdbc.query("""
                select * from privacy_request where user_id = ? and request_type = 'ERASURE'
                  and status in ('REQUESTED', 'DEFERRED') order by created_at desc limit 1
                """, (rs, n) -> map(rs), userId).stream().findFirst();
    }

    @Override
    public Optional<Instant> lastExportAt(UUID userId) {
        return jdbc.query("""
                select created_at from privacy_request where user_id = ? and request_type = 'EXPORT'
                order by created_at desc limit 1
                """, (rs, n) -> rs.getTimestamp("created_at").toInstant(), userId).stream().findFirst();
    }

    @Override
    public List<RequestRow> listForUser(UUID userId) {
        return jdbc.query("select * from privacy_request where user_id = ? order by created_at desc",
                (rs, n) -> map(rs), userId);
    }

    @Override
    public List<RequestRow> listAll(int offset, int limit) {
        return jdbc.query("select * from privacy_request order by created_at desc limit ? offset ?",
                (rs, n) -> map(rs), limit, offset);
    }

    @Override
    public long countAll() {
        Long count = jdbc.queryForObject("select count(*) from privacy_request", Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public void markStatus(UUID id, String status, Instant completedAt, String reason) {
        jdbc.update("update privacy_request set status = ?, completed_at = ?, reason = ? where id = ?",
                status, completedAt == null ? null : Timestamp.from(completedAt), reason, id);
    }

    @Override
    public void revokeSessions(UUID userId) {
        jdbc.update("update refresh_token set revoked_at = now() where user_id = ? and revoked_at is null",
                userId);
    }

    @Override
    public boolean hasOpenObligations(UUID userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from marketplace_order
                    where (buyer_id = ? or seller_id = ?) and status in ('AWAITING_PAYMENT', 'PAID'))
                """, Boolean.class, userId, userId));
    }

    @Override
    public void anonymizeUser(UUID userId, String placeholderEmail, Instant now) {
        jdbc.update("""
                update app_user set email = ?, display_name = 'Deleted user', password_hash = null,
                    phone_e164 = null, city = null, contact_sharing_enabled = false, status = 'DELETED',
                    anonymized_at = ?, updated_at = now(), version = version + 1
                where id = ?
                """, placeholderEmail, Timestamp.from(now), userId);
    }

    @Override
    public void archiveListings(UUID userId) {
        jdbc.update("""
                update listing set status = 'ARCHIVED', updated_at = now()
                where seller_id = ? and status in ('ACTIVE', 'DRAFT', 'SUSPENDED')
                """, userId);
    }

    @Override
    public void deleteImages(UUID userId) {
        jdbc.update("delete from listing_image where listing_id in (select id from listing where seller_id = ?)",
                userId);
        jdbc.update("update media_upload set status = 'DELETED' where owner_id = ?", userId);
    }

    @Override
    public void blankInquiryMessages(UUID userId) {
        jdbc.update("update inquiry_message set body = '[deleted]' where sender_id = ?", userId);
    }

    @Override
    public void restoreAccount(UUID userId) {
        jdbc.update("update app_user set status = 'ACTIVE', updated_at = now() where id = ?", userId);
    }

    @Override
    public void recordConsent(UUID userId, String consentType, boolean granted) {
        if (granted) {
            jdbc.update("""
                    insert into consent_record (user_id, consent_type, document_version, source)
                    values (?, ?, '2026-01', 'WEB')
                    """, userId, consentType);
        } else {
            jdbc.update("""
                    update consent_record set revoked_at = now()
                    where user_id = ? and consent_type = ? and revoked_at is null
                    """, userId, consentType);
        }
    }

    @Override
    public void setContactSharing(UUID userId, boolean enabled) {
        jdbc.update("""
                update app_user set contact_sharing_enabled = ?, contact_sharing_updated_at = now(),
                    updated_at = now() where id = ?
                """, enabled, userId);
    }

    @Override
    public void writeAudit(UUID actorId, String action, String targetType, UUID targetId, String metadata) {
        jdbc.update("""
                insert into audit_log (actor_id, action, target_type, target_id, metadata)
                values (?, ?, ?, ?, ?::jsonb)
                """, actorId, action, targetType, targetId, metadata);
    }

    @Override
    public List<RequestRow> dueErasures(Instant now) {
        return jdbc.query("""
                select * from privacy_request where request_type = 'ERASURE'
                  and status in ('REQUESTED', 'DEFERRED') and grace_ends_at <= ?
                order by created_at
                """, (rs, n) -> map(rs), Timestamp.from(now));
    }

    @Override
    public Map<String, Object> exportPayload(UUID userId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("exportedAt", Instant.now().toString());
        payload.put("profile", one("select id, email, display_name, phone_e164, city, "
                + "contact_sharing_enabled, status, created_at from app_user where id = ?", userId));
        payload.put("consents", jdbc.queryForList("select consent_type, document_version, granted_at, "
                + "revoked_at from consent_record where user_id = ? order by granted_at", userId));
        payload.put("listings", jdbc.queryForList("select id, title, description, status, price_amount_minor, "
                + "price_currency, created_at from listing where seller_id = ? order by created_at", userId));
        payload.put("bids", jdbc.queryForList("select id, listing_id, amount_minor, currency, status, placed_at "
                + "from bid where bidder_id = ? order by placed_at", userId));
        payload.put("orders", jdbc.queryForList("select id, listing_id, buyer_id, seller_id, status, "
                + "total_minor, currency, created_at, paid_at from marketplace_order "
                + "where buyer_id = ? or seller_id = ? order by created_at", userId, userId));
        payload.put("inquiries", jdbc.queryForList("select m.id, m.thread_id, m.body, m.created_at "
                + "from inquiry_message m where m.sender_id = ? order by m.created_at", userId));
        payload.put("reports", jdbc.queryForList("select id, listing_id, reason_code, details, "
                + "status, created_at from report where reporter_id = ? order by created_at", userId));
        payload.put("audit", jdbc.queryForList("select action, target_type, created_at from audit_log "
                + "where actor_id = ? order by created_at", userId));
        return payload;
    }

    private Map<String, Object> one(String sql, UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, id);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    @Override
    public int purgeRefreshTokens(Instant before) {
        return jdbc.update("delete from refresh_token where expires_at < ?", Timestamp.from(before));
    }

    @Override
    public int purgeLoginAttempts(Instant before) {
        return jdbc.update("delete from login_attempt where attempted_at < ?", Timestamp.from(before));
    }

    @Override
    public int purgeIdempotencyKeys(Instant before) {
        return jdbc.update("delete from idempotency_key where created_at < ?", Timestamp.from(before));
    }

    @Override
    public int purgeBannerStats(LocalDate before) {
        return jdbc.update("delete from banner_daily_stat where day < ?", java.sql.Date.valueOf(before));
    }

    private static RequestRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp completed = rs.getTimestamp("completed_at");
        Timestamp grace = rs.getTimestamp("grace_ends_at");
        Timestamp expires = rs.getTimestamp("archive_expires_at");
        return new RequestRow(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("request_type"), rs.getString("status"),
                rs.getTimestamp("created_at").toInstant(),
                completed == null ? null : completed.toInstant(),
                grace == null ? null : grace.toInstant(),
                expires == null ? null : expires.toInstant(),
                rs.getBytes("archive"), rs.getString("reason"));
    }
}
