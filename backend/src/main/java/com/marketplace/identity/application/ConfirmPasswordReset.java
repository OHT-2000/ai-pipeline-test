package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.PasswordPolicy;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.FieldViolation;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** FR-306: a valid token sets a new password and revokes every session. */
@Service
public class ConfirmPasswordReset {

    private final AccountRepository accounts;
    private final PasswordResetTokenRepository resetTokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordHasher passwordHasher;
    private final Clock clock;

    public ConfirmPasswordReset(AccountRepository accounts, PasswordResetTokenRepository resetTokens,
                                RefreshTokenRepository refreshTokens, PasswordHasher passwordHasher, Clock clock) {
        this.accounts = accounts;
        this.resetTokens = resetTokens;
        this.refreshTokens = refreshTokens;
        this.passwordHasher = passwordHasher;
        this.clock = clock;
    }

    public Optional<DomainError> handle(String rawToken, String newPassword) {
        Instant now = clock.instant();
        Optional<PasswordResetTokenRepository.ResetToken> token = rawToken == null || rawToken.isBlank()
                ? Optional.empty()
                : resetTokens.findByHash(TokenHasher.sha256(rawToken));
        if (token.isEmpty() || !token.get().isUsable(now)) {
            return Optional.of(invalidToken());
        }
        Optional<Account> account = accounts.findById(token.get().userId());
        if (account.isEmpty()) {
            return Optional.of(invalidToken());
        }
        Optional<DomainError> weak = PasswordPolicy.validate(newPassword, account.get().email());
        if (weak.isPresent()) {
            return weak;
        }
        accounts.updatePassword(account.get().id(), passwordHasher.hash(newPassword), now);
        resetTokens.markUsed(token.get().id(), now);
        refreshTokens.revokeAllForUser(account.get().id(), now);
        return Optional.empty();
    }

    private static DomainError invalidToken() {
        return new DomainError("MARKETPLACE_VALIDATION_FAILED", "The reset link is invalid or has expired",
                List.of(new FieldViolation("token", "is invalid or has expired")));
    }
}
