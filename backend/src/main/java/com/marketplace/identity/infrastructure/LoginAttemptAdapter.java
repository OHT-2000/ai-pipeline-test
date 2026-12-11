package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.LoginAttemptRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LoginAttemptAdapter implements LoginAttemptRepository {

    private final JdbcTemplate jdbc;

    public LoginAttemptAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(UUID userId, String emailHash, String ipHash, boolean success, Instant at) {
        jdbc.update("""
                insert into login_attempt (user_id, email_hash, ip_hash, success, attempted_at)
                values (?, ?, ?, ?, ?)
                """, userId, emailHash, ipHash, success, Timestamp.from(at));
    }

    @Override
    public int countFailuresSince(String emailHash, Instant since) {
        Integer count = jdbc.queryForObject("""
                select count(*) from login_attempt
                where email_hash = ? and success = false and attempted_at > ?
                """, Integer.class, emailHash, Timestamp.from(since));
        return count == null ? 0 : count;
    }
}
