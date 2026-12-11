package com.marketplace.identity.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;

/** FR-305: revoke the presented family; logout never fails. */
@Service
public class LogoutUser {

    private final RefreshTokenRepository refreshTokens;
    private final Clock clock;

    public LogoutUser(RefreshTokenRepository refreshTokens, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    public void handle(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        refreshTokens.findByHash(TokenHasher.sha256(rawToken))
                .ifPresent(token -> refreshTokens.revokeFamily(token.familyId(), now));
    }
}
