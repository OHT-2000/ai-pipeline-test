package com.marketplace.selling.application;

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
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class CreateDraft {

    private final ListingRepository listings;
    private final CategoryRepository categories;
    private final Clock clock;

    public CreateDraft(ListingRepository listings, CategoryRepository categories, Clock clock) {
        this.listings = listings;
        this.categories = categories;
        this.clock = clock;
    }

    public Result<Listing> handle(AuthenticatedUser actor, ListingDraft draft) {
        Instant now = clock.instant();
        Optional<DomainError> invalid = ListingRules.validateDraft(draft, now);
        if (invalid.isPresent()) {
            return Result.err(invalid.get());
        }
        if (categories.findById(draft.categoryId()).isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The category does not exist"));
        }
        Listing listing = new Listing(UUID.randomUUID(), actor.id(), draft.categoryId(), draft.title().trim(),
                draft.description().trim(), draft.condition(), draft.saleMode(), ListingStatus.DRAFT, 0,
                draft.saleMode() == SaleMode.FIXED_PRICE ? draft.price() : null,
                draft.saleMode() == SaleMode.AUCTION ? draft.auction() : null, null, null, null, now, now);
        return Result.ok(listings.insert(listing));
    }
}
