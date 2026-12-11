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
public class RemoveImage {

    private final ListingRepository listings;

    public RemoveImage(ListingRepository listings) {
        this.listings = listings;
    }

    public Result<Listing> handle(AuthenticatedUser actor, UUID listingId, UUID imageId) {
        Optional<Listing> found = listings.findById(listingId);
        if (found.isEmpty()) {
            return Result.err(ListingAccess.notFound());
        }
        Listing listing = found.get();
        Optional<DomainError> denied = ListingAccess.requireOwner(listing, actor);
        if (denied.isPresent()) {
            return Result.err(denied.get());
        }
        if (listing.status() == ListingStatus.ARCHIVED) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "An archived listing cannot change"));
        }
        if (listings.imagesOf(listingId).stream().noneMatch(image -> image.id().equals(imageId))) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The image does not exist"));
        }
        listings.removeImage(listingId, imageId);
        return Result.ok(listing);
    }
}
