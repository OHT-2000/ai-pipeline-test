package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingRules;
import com.marketplace.selling.domain.ListingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PublishListing {

    private final ListingRepository listings;
    private final Clock clock;

    public PublishListing(ListingRepository listings, Clock clock) {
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
        if (listing.status() != ListingStatus.DRAFT) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "Only a draft can be published"));
        }
        Instant now = clock.instant();
        Optional<DomainError> blocked = ListingRules.canPublish(listing, listings.imageCount(id), now);
        if (blocked.isPresent()) {
            return Result.err(blocked.get());
        }
        Listing published = listing.withStatus(ListingStatus.ACTIVE, now, null, now);
        if (!listings.update(published, version)) {
            return Result.err(DomainError.of(ErrorCodes.VERSION_CONFLICT,
                    "The listing was changed by another session"));
        }
        return Result.ok(published);
    }
}
