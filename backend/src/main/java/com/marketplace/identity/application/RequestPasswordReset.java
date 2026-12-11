package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * FR-306: the caller always receives the same acknowledgement; only an existing account receives a
 * token, which is logged instead of emailed (A-10).
 */
@Service
public class RequestPasswordReset {

    private static final Duration TTL = Duration.ofHours(1);

    private final AccountRepository accounts;
    private final PasswordResetTokenRepository resetTokens;
    private final Mailer mailer;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RequestPasswordReset(AccountRepository accounts, PasswordResetTokenRepository resetTokens, Mailer mailer,
                                Clock clock) {
        this.accounts = accounts;
        this.resetTokens = resetTokens;
        this.mailer = mailer;
        this.clock = clock;
    }

    public void handle(String rawEmail) {
        Optional<Account> account = accounts.findByEmail(EmailNormalizer.normalize(rawEmail));
        if (account.isEmpty()) {
            return;
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        resetTokens.insert(account.get().id(), TokenHasher.sha256(rawToken), now.plus(TTL));
        mailer.sendPasswordReset(account.get().email(), rawToken);
    }
}
