package com.marketplace.identity.application;

import com.marketplace.identity.domain.AccountStatus;
import com.marketplace.identity.domain.Role;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record AuthResult(
        AuthUser user,
        String accessToken,
        long expiresInSeconds,
        String refreshToken,
        Instant refreshExpiresAt) {

    public record AuthUser(UUID id, String email, String displayName, Set<Role> roles, AccountStatus status) {

        public static AuthUser from(com.marketplace.identity.domain.Account account) {
            return new AuthUser(account.id(), account.email(), account.displayName(), account.roles(),
                    account.status());
        }
    }
}
