package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.PasswordPolicy;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** FR-308: change the password after proving the current one; revoke every session. */
@Service
public class ChangePassword {

    private final AccountRepository accounts;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordHasher passwordHasher;
    private final Clock clock;

    public ChangePassword(AccountRepository accounts, RefreshTokenRepository refreshTokens,
                          PasswordHasher passwordHasher, Clock clock) {
        this.accounts = accounts;
        this.refreshTokens = refreshTokens;
        this.passwordHasher = passwordHasher;
        this.clock = clock;
    }

    public Optional<DomainError> handle(UUID userId, String currentPassword, String newPassword) {
        Optional<Account> account = accounts.findById(userId);
        if (account.isEmpty() || account.get().passwordHash() == null
                || !passwordHasher.matches(currentPassword, account.get().passwordHash())) {
            return Optional.of(DomainError.of(ErrorCodes.INVALID_CREDENTIALS, "The current password is not correct"));
        }
        Optional<DomainError> weak = PasswordPolicy.validate(newPassword, account.get().email());
        if (weak.isPresent()) {
            return weak;
        }
        Instant now = clock.instant();
        accounts.updatePassword(userId, passwordHasher.hash(newPassword), now);
        refreshTokens.revokeAllForUser(userId, now);
        return Optional.empty();
    }
}
