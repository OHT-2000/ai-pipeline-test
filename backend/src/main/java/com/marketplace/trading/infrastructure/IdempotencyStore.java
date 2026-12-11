package com.marketplace.trading.infrastructure;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** RULE-105: a repeated key returns the original response instead of repeating the effect. */
@Repository
public class IdempotencyStore {

    public record Stored(String endpoint, int status, String body, String requestHash) {
    }

    private final JdbcTemplate jdbc;

    public IdempotencyStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The platform table keys on the user and the key alone, so the endpoint is compared by the caller. */
    public Optional<Stored> find(UUID userId, String key) {
        List<Stored> rows = jdbc.query("""
                select endpoint, response_status, response_body, request_hash from idempotency_key
                where user_id = ? and key = ?
                """, (rs, rowNum) -> new Stored(rs.getString(1), rs.getInt(2), rs.getString(3),
                        rs.getString(4)), userId, key);
        return rows.stream().findFirst();
    }

    public void save(UUID userId, String endpoint, String key, String hash, int status, String body) {
        jdbc.update("""
                insert into idempotency_key (user_id, endpoint, key, request_hash, response_status, response_body)
                values (?, ?, ?, ?, ?, ?::jsonb) on conflict (user_id, key) do nothing
                """, userId, endpoint, key, hash, status, body);
    }

    public static String hash(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
