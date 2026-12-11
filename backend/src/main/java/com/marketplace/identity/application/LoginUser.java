package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** FR-303 + RULE-303/304: credential check with lockout and account-status gating. */
@Service
public class LoginUser {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCKOUT_WINDOW = Duration.ofMinutes(15);

    private final AccountRepository accounts;
    private final LoginAttemptRepository attempts;
    private final PasswordHasher passwordHasher;
    private final SessionIssuer sessions;
    private final Clock clock;

    public LoginUser(AccountRepository accounts, LoginAttemptRepository attempts, PasswordHasher passwordHasher,
                     SessionIssuer sessions, Clock clock) {
        this.accounts = accounts;
        this.attempts = attempts;
        this.passwordHasher = passwordHasher;
        this.sessions = sessions;
        this.clock = clock;
    }

    public Result<AuthResult> handle(String rawEmail, String password, RequestContext context) {
        String email = EmailNormalizer.normalize(rawEmail);
        String emailHash = HexFormat.of().formatHex(TokenHasher.sha256(email));
        Instant now = clock.instant();
        String ipHash = SessionIssuer.fingerprint(context.ipAddress());

        if (attempts.countFailuresSince(emailHash, now.minus(LOCKOUT_WINDOW)) >= MAX_FAILURES) {
            return Result.err(DomainError.of(ErrorCodes.ACCOUNT_LOCKED,
                    "Too many failed sign-in attempts. Try again in a few minutes"));
        }

        Optional<Account> found = accounts.findByEmail(email);
        if (found.isEmpty() || found.get().passwordHash() == null
                || !passwordHasher.matches(password, found.get().passwordHash())) {
            attempts.record(found.map(Account::id).orElse(null), emailHash, ipHash, false, now);
            return Result.err(DomainError.of(ErrorCodes.INVALID_CREDENTIALS, "Invalid email or password"));
        }

        Account account = found.get();
        Optional<DomainError> rejection = account.signInRejection();
        if (rejection.isPresent()) {
            return Result.err(rejection.get());
        }

        attempts.record(account.id(), emailHash, ipHash, true, now);
        accounts.recordSuccessfulLogin(account.id(), now);
        return Result.ok(sessions.issueNewFamily(account, context));
    }
}
