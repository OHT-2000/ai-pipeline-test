package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.selling.domain.Listing;
import java.util.Optional;

/** RULE-506: only the seller may edit; an administrator has no content authority (AC-043). */
public final class ListingAccess {

    private ListingAccess() {
    }

    public static Optional<DomainError> requireOwner(Listing listing, AuthenticatedUser actor) {
        if (listing.isOwnedBy(actor.id())) {
            return Optional.empty();
        }
        return Optional.of(DomainError.of(ErrorCodes.NOT_OWNER, "Only the seller can change this listing"));
    }

    public static DomainError notFound() {
        return DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist");
    }
}
