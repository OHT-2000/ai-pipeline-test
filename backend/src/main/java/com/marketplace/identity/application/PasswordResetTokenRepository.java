package com.marketplace.identity.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetTokenRepository {

    void insert(UUID userId, byte[] tokenHash, Instant expiresAt);

    Optional<ResetToken> findByHash(byte[] tokenHash);

    void markUsed(UUID id, Instant at);

    void deleteForUser(UUID userId);

    record ResetToken(UUID id, UUID userId, Instant expiresAt, Instant usedAt) {
        public boolean isUsable(Instant now) {
            return usedAt == null && expiresAt.isAfter(now);
        }
    }
}
