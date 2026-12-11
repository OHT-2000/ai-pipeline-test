package com.marketplace.selling.domain;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.money.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** RULE-501…RULE-504, RULE-507 and RULE-510 as pure functions so the rules stay testable. */
public final class ListingRules {

    public static final long MIN_PRICE_MINOR = 1L;
    public static final long MAX_PRICE_MINOR = 100_000_000L;
    public static final Duration MIN_AUCTION_WINDOW = Duration.ofHours(1);
    public static final Duration MAX_AUCTION_WINDOW = Duration.ofDays(30);
    public static final int MIN_TITLE = 5;
    public static final int MAX_TITLE = 120;
    public static final int MIN_DESCRIPTION = 20;
    public static final int MAX_DESCRIPTION = 4000;
    public static final int MAX_IMAGES = 8;
    public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    private ListingRules() {
    }

    public static Optional<DomainError> validateDraft(ListingDraft draft, Instant now) {
        List<FieldViolation> violations = new ArrayList<>();
        String title = draft.title() == null ? "" : draft.title().trim();
        String description = draft.description() == null ? "" : draft.description().trim();
        if (title.length() < MIN_TITLE || title.length() > MAX_TITLE) {
            violations.add(new FieldViolation("title", "must be between 5 and 120 characters"));
        }
        if (description.length() < MIN_DESCRIPTION || description.length() > MAX_DESCRIPTION) {
            violations.add(new FieldViolation("description", "must be between 20 and 4000 characters"));
        }
        if (draft.categoryId() == null) {
            violations.add(new FieldViolation("categoryId", "is required"));
        }
        if (draft.condition() == null) {
            violations.add(new FieldViolation("condition", "is required"));
        }
        if (!violations.isEmpty()) {
            return Optional.of(DomainError.validation("The listing details are not valid", violations));
        }
        return switch (draft.saleMode()) {
            case FIXED_PRICE -> validateFixedPrice(draft);
            case AUCTION -> validateAuction(draft, now);
        };
    }

    private static Optional<DomainError> validateFixedPrice(ListingDraft draft) {
        if (draft.price() == null || !isAcceptablePrice(draft.price())) {
            return Optional.of(DomainError.of(ErrorCodes.INVALID_PRICE_TERMS,
                    "A fixed-price listing needs a price between 0.01 and 1 000 000.00 EUR"));
        }
        return Optional.empty();
    }

    private static Optional<DomainError> validateAuction(ListingDraft draft, Instant now) {
        AuctionTerms terms = draft.auction();
        if (terms == null || !isAcceptablePrice(terms.startPrice()) || terms.endsAt() == null
                || !isAcceptablePrice(terms.minimumIncrement())) {
            return Optional.of(DomainError.of(ErrorCodes.INVALID_AUCTION_WINDOW,
                    "An auction needs a start price, a minimum increment and an end time"));
        }
        if (terms.reservePrice() != null && !isAcceptablePrice(terms.reservePrice())) {
            return Optional.of(DomainError.of(ErrorCodes.INVALID_PRICE_TERMS, "The reserve price is not acceptable"));
        }
        if (terms.buyNowPrice() != null && !isAcceptablePrice(terms.buyNowPrice())) {
            return Optional.of(DomainError.of(ErrorCodes.INVALID_PRICE_TERMS, "The buy-now price is not acceptable"));
        }
        Duration window = Duration.between(now, terms.endsAt());
        if (window.compareTo(MIN_AUCTION_WINDOW) < 0 || window.compareTo(MAX_AUCTION_WINDOW) > 0) {
            return Optional.of(DomainError.of(ErrorCodes.INVALID_AUCTION_WINDOW,
                    "An auction must end between 1 hour and 30 days from now"));
        }
        return Optional.empty();
    }

    private static boolean isAcceptablePrice(Money money) {
        return money != null && money.amountMinor() >= MIN_PRICE_MINOR && money.amountMinor() <= MAX_PRICE_MINOR
                && "EUR".equals(money.currency());
    }

    /** RULE-504: publication prerequisites, reported as a 422 with the missing field. */
    public static Optional<DomainError> canPublish(Listing listing, int imageCount, Instant now) {
        List<FieldViolation> missing = new ArrayList<>();
        if (imageCount == 0) {
            missing.add(new FieldViolation("images", "at least one image is required"));
        }
        if (listing.saleMode() == SaleMode.AUCTION && listing.auction() != null
                && !listing.auction().endsAt().isAfter(now)) {
            missing.add(new FieldViolation("auction.endsAt", "must be in the future"));
        }
        if (missing.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(DomainError.unprocessable(ErrorCodes.LISTING_NOT_PUBLISHABLE,
                "The listing is not publishable yet", missing));
    }

    public static Optional<DomainError> validateImageUpload(String contentType, long byteSize) {
        if (byteSize > MAX_IMAGE_BYTES) {
            return Optional.of(DomainError.of(ErrorCodes.IMAGE_TOO_LARGE, "Images may not exceed 5 MiB"));
        }
        if (!"image/jpeg".equals(contentType) && !"image/png".equals(contentType)) {
            return Optional.of(DomainError.of(ErrorCodes.UNSUPPORTED_IMAGE, "Only JPEG and PNG images are accepted"));
        }
        return Optional.empty();
    }
}
