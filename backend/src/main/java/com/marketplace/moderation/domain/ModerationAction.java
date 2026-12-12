package com.marketplace.moderation.domain;

import java.time.Instant;
import java.util.UUID;

/** RULE-1007: the audit trail; one row per decision, never edited. */
public record ModerationAction(UUID id, UUID actorId, String actorName, String action, String targetType,
                               UUID targetId, String reasonCode, String notes, Instant createdAt) {
}
