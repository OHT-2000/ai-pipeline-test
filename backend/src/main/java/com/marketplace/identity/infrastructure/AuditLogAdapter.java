package com.marketplace.identity.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.identity.application.AuditLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditLogAdapter implements AuditLog {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditLogAdapter(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public void record(Event event) {
        jdbc.update("""
                insert into audit_log (actor_id, action, target_type, target_id, metadata, correlation_id)
                values (?, ?, ?, ?, ?::jsonb, ?)
                """, event.actorId(), event.action(), event.targetType(), event.targetId(), json(event.metadata()),
                event.correlationId());
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? java.util.Map.of() : value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Audit metadata could not be serialized", exception);
        }
    }
}
