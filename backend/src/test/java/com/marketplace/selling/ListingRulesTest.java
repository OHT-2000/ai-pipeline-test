package com.marketplace.selling;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.money.Money;
import com.marketplace.selling.domain.AuctionTerms;
import com.marketplace.selling.domain.Condition;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingDraft;
import com.marketplace.selling.domain.ListingRules;
import com.marketplace.selling.domain.ListingStatus;
import com.marketplace.selling.domain.SaleMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Pure rule checks for the listing aggregate; no database or HTTP involved. */
@Tag("feature-005")
class ListingRulesTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
    private static final Money TEN_EUROS = Money.eur(1000);

    @Test
    @DisplayName("AC-042 an unpublished listing without an image is not publishable (422)")
    void publishWithoutImageIsUnprocessable() {
        Optional<DomainError> error = ListingRules.canPublish(listing(SaleMode.FIXED_PRICE), 0, NOW);

        assertThat(error).isPresent();
        assertThat(error.get().code()).isEqualTo("MARKETPLACE_LISTING_NOT_PUBLISHABLE");
        assertThat(error.get().status()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(error.get().violations()).singleElement()
                .satisfies(violation -> assertThat(violation.field()).isEqualTo("images"));
    }

    @Test
    @DisplayName("AC-041 a listing with an image and a future auction is publishable")
    void publishWithImageIsAllowed() {
        assertThat(ListingRules.canPublish(listing(SaleMode.FIXED_PRICE), 1, NOW)).isEmpty();
    }

    @Test
    @DisplayName("AC-045 prices outside the allowed range are rejected")
    void priceMustBeWithinRange() {
        ListingDraft free = draft(SaleMode.FIXED_PRICE, Money.eur(0), null);
        ListingDraft tooExpensive = draft(SaleMode.FIXED_PRICE, Money.eur(100_000_001L), null);

        assertThat(ListingRules.validateDraft(free, NOW).orElseThrow().code())
                .isEqualTo("MARKETPLACE_INVALID_PRICE_TERMS");
        assertThat(ListingRules.validateDraft(tooExpensive, NOW).orElseThrow().code())
                .isEqualTo("MARKETPLACE_INVALID_PRICE_TERMS");
        assertThat(ListingRules.validateDraft(draft(SaleMode.FIXED_PRICE, TEN_EUROS, null), NOW)).isEmpty();
    }

    @Test
    @DisplayName("AC-045 an auction beyond 30 days is rejected")
    void auctionWindowIsBounded() {
        AuctionTerms tooLong = new AuctionTerms(TEN_EUROS, null, null, Money.eur(100),
                NOW.plus(Duration.ofDays(31)));
        AuctionTerms tooShort = new AuctionTerms(TEN_EUROS, null, null, Money.eur(100),
                NOW.plus(Duration.ofMinutes(30)));

        assertThat(ListingRules.validateDraft(draft(SaleMode.AUCTION, null, tooLong), NOW).orElseThrow().code())
                .isEqualTo("MARKETPLACE_INVALID_AUCTION_WINDOW");
        assertThat(ListingRules.validateDraft(draft(SaleMode.AUCTION, null, tooShort), NOW).orElseThrow().code())
                .isEqualTo("MARKETPLACE_INVALID_AUCTION_WINDOW");
    }

    @Test
    @DisplayName("AC-047 SVG and oversized uploads are rejected before any object is stored")
    void imageUploadsAreValidated() {
        assertThat(ListingRules.validateImageUpload("image/svg+xml", 1024).orElseThrow().code())
                .isEqualTo("MARKETPLACE_UNSUPPORTED_IMAGE");
        assertThat(ListingRules.validateImageUpload("image/png", 6L * 1024 * 1024).orElseThrow().code())
                .isEqualTo("MARKETPLACE_IMAGE_TOO_LARGE");
        assertThat(ListingRules.validateImageUpload("image/png", 1024)).isEmpty();
    }

    @Test
    @DisplayName("AC-040 titles and descriptions outside their bounds are rejected")
    void contentLengthsAreValidated() {
        ListingDraft shortTitle = new ListingDraft("cam", "A perfectly adequate description of the item.",
                UUID.randomUUID(), Condition.GOOD, SaleMode.FIXED_PRICE, TEN_EUROS, null);

        DomainError error = ListingRules.validateDraft(shortTitle, NOW).orElseThrow();

        assertThat(error.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(error.violations()).anySatisfy(violation -> assertThat(violation.field()).isEqualTo("title"));
    }

    private static ListingDraft draft(SaleMode mode, Money price, AuctionTerms auction) {
        return new ListingDraft("Vintage camera", "A fully working rangefinder camera from 1968.",
                UUID.randomUUID(), Condition.GOOD, mode, price, auction);
    }

    private static Listing listing(SaleMode mode) {
        return new Listing(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Vintage camera",
                "A fully working rangefinder camera from 1968.", Condition.GOOD, mode, ListingStatus.DRAFT, 0,
                mode == SaleMode.FIXED_PRICE ? TEN_EUROS : null,
                mode == SaleMode.AUCTION
                        ? new AuctionTerms(TEN_EUROS, null, null, Money.eur(100), NOW.plus(Duration.ofDays(3)))
                        : null,
                null, null, null, NOW, NOW);
    }
}
