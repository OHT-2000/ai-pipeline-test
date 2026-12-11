package com.marketplace.identity.application;

import java.util.Map;
import java.util.UUID;

public interface AuditLog {

    void record(Event event);

    record Event(UUID actorId, String action, String targetType, UUID targetId,
                 Map<String, Object> metadata, String correlationId) {
    }
}
