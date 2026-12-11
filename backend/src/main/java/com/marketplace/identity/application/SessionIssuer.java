package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.RefreshTokenRecord;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Creates and rotates refresh-token families (RULE-306, ADR-004). */
@Service
public class SessionIssuer {

    private static final Duration REFRESH_TTL = Duration.ofDays(14);

    private final RefreshTokenRepository refreshTokens;
    private final AccessTokenIssuer accessTokens;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public SessionIssuer(RefreshTokenRepository refreshTokens, AccessTokenIssuer accessTokens, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.clock = clock;
    }

    public AuthResult issueNewFamily(Account account, RequestContext context) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(REFRESH_TTL);
        String rawToken = newToken();
        refreshTokens.insert(account.id(), UUID.randomUUID(), TokenHasher.sha256(rawToken), now, expiresAt,
                fingerprint(context.userAgent()), fingerprint(context.ipAddress()));
        return result(account, rawToken, expiresAt);
    }

    public AuthResult rotate(RefreshTokenRecord current, Account account, RequestContext context) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(REFRESH_TTL);
        String rawToken = newToken();
        UUID newId = refreshTokens.insert(account.id(), current.familyId(), TokenHasher.sha256(rawToken), now,
                expiresAt, fingerprint(context.userAgent()), fingerprint(context.ipAddress()));
        refreshTokens.markConsumed(current.id(), newId);
        return result(account, rawToken, expiresAt);
    }

    private AuthResult result(Account account, String rawToken, Instant expiresAt) {
        AccessTokenIssuer.IssuedToken access = accessTokens.issue(account, clock.instant());
        return new AuthResult(AuthResult.AuthUser.from(account), access.token(), access.expiresInSeconds(),
                rawToken, expiresAt);
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String fingerprint(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return HexFormat.of().formatHex(TokenHasher.sha256(value));
    }
}
