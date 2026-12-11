package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.ConsentRepository;
import com.marketplace.identity.domain.ConsentType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ConsentAdapter implements ConsentRepository {

    private final JdbcTemplate jdbc;

    public ConsentAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void grant(UUID userId, ConsentType type, String documentVersion, String source) {
        jdbc.update("""
                insert into consent_record (user_id, consent_type, document_version, source)
                values (?, ?, ?, ?)
                """, userId, type.name(), documentVersion, source);
    }

    @Override
    public void revoke(UUID userId, ConsentType type, Instant at) {
        jdbc.update("""
                update consent_record set revoked_at = ?
                where user_id = ? and consent_type = ? and revoked_at is null
                """, Timestamp.from(at), userId, type.name());
    }

    @Override
    public List<ConsentView> activeFor(UUID userId) {
        return jdbc.query("""
                select distinct on (consent_type) consent_type, document_version, granted_at
                from consent_record
                where user_id = ? and revoked_at is null
                order by consent_type, granted_at desc
                """, (rs, rowNum) -> new ConsentView(ConsentType.valueOf(rs.getString("consent_type")),
                        rs.getString("document_version"), rs.getTimestamp("granted_at").toInstant()), userId);
    }
}
