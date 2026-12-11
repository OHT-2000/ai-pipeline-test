package com.marketplace.identity.domain;

import java.time.Instant;
import java.util.UUID;

public record RefreshTokenRecord(
        UUID id,
        UUID userId,
        UUID familyId,
        Instant expiresAt,
        Instant revokedAt,
        UUID replacedById) {

    public boolean isConsumed() {
        return replacedById != null;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }
}
