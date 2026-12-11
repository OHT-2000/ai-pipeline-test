package com.marketplace.identity.application;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.UUID;

/** Shared read path for GET /me and the PATCH response. */
public final class ProfileQueries {

    private ProfileQueries() {
    }

    public static Result<Profile> load(AccountRepository accounts, ConsentRepository consents, UUID userId) {
        return accounts.findById(userId)
                .<Result<Profile>>map(account -> Result.ok(new Profile(AuthResult.AuthUser.from(account),
                        account.phone(), account.city(), account.contactSharingEnabled(), account.createdAt(),
                        consents.activeFor(userId))))
                .orElseGet(() -> Result.err(DomainError.of(ErrorCodes.UNAUTHENTICATED,
                        "The session is no longer valid")));
    }
}
