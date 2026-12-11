package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetManagedListing {

    private final ListingRepository listings;

    public GetManagedListing(ListingRepository listings) {
        this.listings = listings;
    }

    public Result<Listing> handle(AuthenticatedUser actor, UUID id) {
        Optional<Listing> found = listings.findById(id);
        if (found.isEmpty()) {
            return Result.err(ListingAccess.notFound());
        }
        Optional<DomainError> denied = ListingAccess.requireOwner(found.get(), actor);
        if (denied.isPresent()) {
            return Result.err(denied.get());
        }
        return Result.ok(found.get());
    }
}
