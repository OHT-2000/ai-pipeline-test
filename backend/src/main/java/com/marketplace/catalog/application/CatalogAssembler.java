package com.marketplace.catalog.application;

import com.marketplace.catalog.domain.AuctionSummary;
import com.marketplace.catalog.domain.CategorySummary;
import com.marketplace.catalog.domain.ListingCard;
import com.marketplace.catalog.domain.ListingDetail;
import com.marketplace.catalog.domain.SellerContact;
import com.marketplace.catalog.domain.SellerSummary;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.money.Money;
import com.marketplace.selling.application.ObjectStorage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/** Turns a raw projection into the public shapes, applying the visibility rules in one place. */
@Service
public class CatalogAssembler {

    private static final Duration URL_TTL = Duration.ofMinutes(10);
    private static final String ACTIVE = "ACTIVE";

    private final ObjectStorage storage;
    private final Clock clock;

    public CatalogAssembler(ObjectStorage storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    public ListingCard card(ListingRow row) {
        Money high = money(row.currentHighMinor(), row.auctionCurrency());
        boolean reserveMet = reserveMet(row.currentHighMinor(), row.auctionReserveMinor());
        return new ListingCard(row.id(), row.title(), url(row.primaryImageKey()), row.saleMode(),
                money(row.priceAmountMinor(), row.priceCurrency()), high, row.bidCount(), row.auctionEndsAt(),
                remaining(row.auctionEndsAt()), reserveMet, seller(row),
                new CategorySummary(row.categorySlug(), row.categoryName()));
    }

    public ListingDetail detail(ListingRow row, List<String> imageKeys, AuthenticatedUser caller) {
        List<String> images = imageKeys.stream().map(this::url).toList();
        return new ListingDetail(card(row), row.status(), row.description(), row.condition(), images, auction(row),
                canAct(row, caller, true), canAct(row, caller, false));
    }

    public AuctionSummary auction(ListingRow row) {
        Long minimumNext = null;
        if (row.auctionStartMinor() != null) {
            long increment = row.auctionIncrementMinor() == null ? 100L : row.auctionIncrementMinor();
            minimumNext = row.currentHighMinor() == null
                    ? row.auctionStartMinor()
                    : row.currentHighMinor() + increment;
        }
        return new AuctionSummary(money(row.currentHighMinor(), row.auctionCurrency()), row.bidCount(),
                row.auctionEndsAt(), remaining(row.auctionEndsAt()),
                reserveMet(row.currentHighMinor(), row.auctionReserveMinor()),
                money(row.auctionBuyNowMinor(), row.auctionCurrency()),
                money(minimumNext, row.auctionCurrency()));
    }

    /** RULE-902/RULE-906: contact only when the seller consented and the account is active. */
    private SellerSummary seller(ListingRow row) {
        boolean share = row.sellerContactSharing() && ACTIVE.equals(row.sellerStatus());
        SellerContact contact = share ? new SellerContact(row.sellerEmail(), row.sellerPhone()) : null;
        return new SellerSummary(row.sellerId(), row.sellerDisplayName(), row.sellerCity(), contact);
    }

    private boolean canAct(ListingRow row, AuthenticatedUser caller, boolean bidding) {
        if (caller == null || caller.id().equals(row.sellerId())) {
            return false;
        }
        boolean live = row.auctionEndsAt() == null || row.auctionEndsAt().isAfter(clock.instant());
        if (!live) {
            return false;
        }
        return bidding ? "AUCTION".equals(row.saleMode()) : row.auctionBuyNowMinor() != null;
    }

    private long remaining(Instant endsAt) {
        if (endsAt == null) {
            return 0;
        }
        return Math.max(0, Duration.between(clock.instant(), endsAt).getSeconds());
    }

    private String url(String objectKey) {
        return objectKey == null ? null : storage.presignGet(objectKey, URL_TTL);
    }

    private static boolean reserveMet(Long highMinor, Long reserveMinor) {
        return highMinor != null && (reserveMinor == null || highMinor >= reserveMinor);
    }

    private static Money money(Long amount, String currency) {
        return amount == null ? null : new Money(amount, currency);
    }
}
