package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ArchiveListing {

    private final ListingRepository listings;
    private final Clock clock;

    public ArchiveListing(ListingRepository listings, Clock clock) {
        this.listings = listings;
        this.clock = clock;
    }

    public Result<Listing> handle(AuthenticatedUser actor, UUID id, int version) {
        Optional<Listing> found = listings.findById(id);
        if (found.isEmpty()) {
            return Result.err(ListingAccess.notFound());
        }
        Listing listing = found.get();
        Optional<DomainError> denied = ListingAccess.requireOwner(listing, actor);
        if (denied.isPresent()) {
            return Result.err(denied.get());
        }
        if (listing.version() != version) {
            return Result.err(DomainError.of(ErrorCodes.VERSION_CONFLICT,
                    "The listing was changed by another session"));
        }
        if (listing.status() != ListingStatus.ACTIVE) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Only a live listing can be archived"));
        }
        Instant now = clock.instant();
        Listing archived = listing.withStatus(ListingStatus.ARCHIVED, listing.publishedAt(), now, now);
        if (!listings.update(archived, version)) {
            return Result.err(DomainError.of(ErrorCodes.VERSION_CONFLICT,
                    "The listing was changed by another session"));
        }
        return Result.ok(archived);
    }
}
