package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.PasswordResetTokenRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PasswordResetTokenAdapter implements PasswordResetTokenRepository {

    private final JdbcTemplate jdbc;

    public PasswordResetTokenAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(UUID userId, byte[] tokenHash, Instant expiresAt) {
        jdbc.update("insert into password_reset_token (user_id, token_hash, expires_at) values (?, ?, ?)",
                userId, tokenHash, Timestamp.from(expiresAt));
    }

    @Override
    public Optional<ResetToken> findByHash(byte[] tokenHash) {
        return jdbc.query("""
                select id, user_id, expires_at, used_at from password_reset_token where token_hash = ?
                """, (rs, rowNum) -> new ResetToken(
                        rs.getObject("id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("used_at") == null ? null : rs.getTimestamp("used_at").toInstant()),
                tokenHash).stream().findFirst();
    }

    @Override
    public void markUsed(UUID id, Instant at) {
        jdbc.update("update password_reset_token set used_at = ? where id = ?", Timestamp.from(at), id);
    }

    @Override
    public void deleteForUser(UUID userId) {
        jdbc.update("delete from password_reset_token where user_id = ? and used_at is null", userId);
    }
}
