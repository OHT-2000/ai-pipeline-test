package com.marketplace.identity.application;

import com.marketplace.identity.domain.RefreshTokenRecord;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {

    UUID insert(UUID userId, UUID familyId, byte[] tokenHash, Instant issuedAt, Instant expiresAt,
                String userAgentHash, String ipHash);

    Optional<RefreshTokenRecord> findByHash(byte[] tokenHash);

    void markConsumed(UUID id, UUID replacedById);

    void revokeFamily(UUID familyId, Instant at);

    void revokeAllForUser(UUID userId, Instant at);
}
