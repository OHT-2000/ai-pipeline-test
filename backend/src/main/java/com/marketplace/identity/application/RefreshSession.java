package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.RefreshTokenRecord;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** FR-304 + RULE-306: rotation with reuse detection that revokes the whole family. */
@Service
public class RefreshSession {

    private final RefreshTokenRepository refreshTokens;
    private final AccountRepository accounts;
    private final SessionIssuer sessions;
    private final Clock clock;

    public RefreshSession(RefreshTokenRepository refreshTokens, AccountRepository accounts, SessionIssuer sessions,
                          Clock clock) {
        this.refreshTokens = refreshTokens;
        this.accounts = accounts;
        this.sessions = sessions;
        this.clock = clock;
    }

    public Result<AuthResult> handle(String rawToken, RequestContext context) {
        if (rawToken == null || rawToken.isBlank()) {
            return invalid();
        }
        Instant now = clock.instant();
        Optional<RefreshTokenRecord> found = refreshTokens.findByHash(TokenHasher.sha256(rawToken));
        if (found.isEmpty()) {
            return invalid();
        }
        RefreshTokenRecord token = found.get();
        if (token.isRevoked()) {
            return invalid();
        }
        if (token.isConsumed()) {
            refreshTokens.revokeFamily(token.familyId(), now);
            return invalid();
        }
        if (token.isExpired(now)) {
            return invalid();
        }
        Optional<Account> account = accounts.findById(token.userId());
        if (account.isEmpty()) {
            return invalid();
        }
        Optional<DomainError> rejection = account.get().signInRejection();
        if (rejection.isPresent()) {
            refreshTokens.revokeFamily(token.familyId(), now);
            return Result.err(rejection.get());
        }
        return Result.ok(sessions.rotate(token, account.get(), context));
    }

    private static Result<AuthResult> invalid() {
        return Result.err(DomainError.of(ErrorCodes.INVALID_REFRESH_TOKEN, "The session is no longer valid"));
    }
}
