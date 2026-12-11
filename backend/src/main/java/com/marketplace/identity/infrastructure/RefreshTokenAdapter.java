package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.RefreshTokenRepository;
import com.marketplace.identity.domain.RefreshTokenRecord;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RefreshTokenAdapter implements RefreshTokenRepository {

    private final JdbcTemplate jdbc;

    public RefreshTokenAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID insert(UUID userId, UUID familyId, byte[] tokenHash, Instant issuedAt, Instant expiresAt,
                       String userAgentHash, String ipHash) {
        List<UUID> ids = jdbc.query("""
                insert into refresh_token (user_id, family_id, token_hash, issued_at, expires_at, user_agent_hash, ip_hash)
                values (?, ?, ?, ?, ?, ?, ?)
                returning id
                """, (rs, rowNum) -> rs.getObject("id", UUID.class),
                userId, familyId, tokenHash, Timestamp.from(issuedAt), Timestamp.from(expiresAt), userAgentHash,
                ipHash);
        return ids.get(0);
    }

    @Override
    public Optional<RefreshTokenRecord> findByHash(byte[] tokenHash) {
        return jdbc.query("""
                select id, user_id, family_id, expires_at, revoked_at, replaced_by_id
                from refresh_token where token_hash = ?
                """, (rs, rowNum) -> new RefreshTokenRecord(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getObject("family_id", UUID.class),
                        rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("revoked_at") == null ? null : rs.getTimestamp("revoked_at").toInstant(),
                        rs.getObject("replaced_by_id", UUID.class)), tokenHash).stream().findFirst();
    }

    @Override
    public void markConsumed(UUID id, UUID replacedById) {
        jdbc.update("update refresh_token set replaced_by_id = ? where id = ?", replacedById, id);
    }

    @Override
    public void revokeFamily(UUID familyId, Instant at) {
        jdbc.update("update refresh_token set revoked_at = ? where family_id = ? and revoked_at is null",
                Timestamp.from(at), familyId);
    }

    @Override
    public void revokeAllForUser(UUID userId, Instant at) {
        jdbc.update("update refresh_token set revoked_at = ? where user_id = ? and revoked_at is null",
                Timestamp.from(at), userId);
    }
}
