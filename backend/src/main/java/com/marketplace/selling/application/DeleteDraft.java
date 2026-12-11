package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class DeleteDraft {

    private final ListingRepository listings;

    public DeleteDraft(ListingRepository listings) {
        this.listings = listings;
    }

    public Result<Boolean> handle(AuthenticatedUser actor, UUID id) {
        Optional<Listing> found = listings.findById(id);
        if (found.isEmpty()) {
            return Result.err(ListingAccess.notFound());
        }
        Optional<DomainError> denied = ListingAccess.requireOwner(found.get(), actor);
        if (denied.isPresent()) {
            return Result.err(denied.get());
        }
        if (found.get().status() != ListingStatus.DRAFT) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "Only a draft can be deleted"));
        }
        listings.delete(id);
        return Result.ok(Boolean.TRUE);
    }
}
