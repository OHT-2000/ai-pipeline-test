package com.marketplace.selling.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingDraft;
import com.marketplace.selling.domain.ListingRules;
import com.marketplace.selling.domain.ListingStatus;
import com.marketplace.selling.domain.SaleMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class UpdateListing {

    private final ListingRepository listings;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public UpdateListing(ListingRepository listings, ObjectMapper objectMapper, Clock clock) {
        this.listings = listings;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public Result<Listing> handle(AuthenticatedUser actor, UUID id, ListingDraft draft, int version) {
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
        if (listing.status() == ListingStatus.ARCHIVED) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "An archived listing cannot be edited"));
        }
        Instant now = clock.instant();
        Optional<DomainError> invalid = ListingRules.validateDraft(draft, now);
        if (invalid.isPresent()) {
            return Result.err(invalid.get());
        }
        boolean termsChanged = listing.saleMode() != draft.saleMode()
                || !Objects.equals(listing.price(), draft.price())
                || !Objects.equals(listing.auction(), draft.auction());
        if (listing.status() == ListingStatus.ACTIVE && termsChanged) {
            return Result.err(DomainError.of(ErrorCodes.AUCTION_TERMS_LOCKED,
                    "Sale terms cannot change once a listing is live"));
        }
        if (listing.status() == ListingStatus.ACTIVE) {
            listings.writeRevision(id, actor.id(), "content edited", snapshot(listing));
        }
        Listing updated = new Listing(listing.id(), listing.sellerId(), draft.categoryId(), draft.title().trim(),
                draft.description().trim(), draft.condition(), draft.saleMode(), listing.status(), version + 1,
                draft.saleMode() == SaleMode.FIXED_PRICE ? draft.price() : null,
                draft.saleMode() == SaleMode.AUCTION ? draft.auction() : null, listing.publishedAt(),
                listing.archivedAt(), listing.suspendedReasonCode(), listing.createdAt(), now);
        if (!listings.update(updated, version)) {
            return Result.err(DomainError.of(ErrorCodes.VERSION_CONFLICT,
                    "The listing was changed by another session"));
        }
        return Result.ok(updated);
    }

    private String snapshot(Listing listing) {
        try {
            return objectMapper.writeValueAsString(Map.of("title", listing.title(),
                    "description", listing.description(), "status", listing.status().name(),
                    "version", listing.version()));
        } catch (JsonProcessingException failure) {
            return "{}";
        }
    }
}
