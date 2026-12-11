package com.marketplace.selling.application;

import com.marketplace.access.application.PageResult;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingStatus;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class ListMyListings {

    private static final int MAX_SIZE = 100;

    private final ListingRepository listings;

    public ListMyListings(ListingRepository listings) {
        this.listings = listings;
    }

    public Result<PageResult<Listing>> handle(AuthenticatedUser actor, String status, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        ListingStatus filter = status == null || status.isBlank() ? null
                : ListingStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        long total = listings.countBySeller(actor.id(), filter);
        List<Listing> items = listings.findBySeller(actor.id(), filter, (safePage - 1) * safeSize, safeSize);
        return Result.ok(PageResult.of(items, safePage, safeSize, total));
    }
}
