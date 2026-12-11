package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingRules;
import com.marketplace.selling.domain.ListingStatus;
import com.marketplace.selling.domain.MediaUpload;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AttachImage {

    private final ListingRepository listings;
    private final MediaRepository media;

    public AttachImage(ListingRepository listings, MediaRepository media) {
        this.listings = listings;
        this.media = media;
    }

    public Result<Listing> handle(AuthenticatedUser actor, UUID listingId, UUID mediaId, boolean primary) {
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
        Optional<MediaUpload> upload = media.findById(mediaId);
        if (upload.isEmpty() || !upload.get().isOwnedBy(actor.id())) {
            return Result.err(DomainError.of(ErrorCodes.MEDIA_NOT_FOUND, "The media does not exist"));
        }
        if (!upload.get().isReady()) {
            return Result.err(DomainError.validation("The media is not ready",
                    List.of(new FieldViolation("mediaId", "must be a completed upload"))));
        }
        if (upload.get().isAttached()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "The media is already attached"));
        }
        if (listings.imageCount(listingId) >= ListingRules.MAX_IMAGES) {
            return Result.err(DomainError.validation("A listing may hold at most 8 images",
                    List.of(new FieldViolation("images", "maximum of 8"))));
        }
        boolean makePrimary = primary || listings.imageCount(listingId) == 0;
        listings.addImage(listingId, mediaId, makePrimary);
        media.attach(mediaId, listingId);
        return Result.ok(listing.withVersion(listing.version(), listing.updatedAt()));
    }
}
