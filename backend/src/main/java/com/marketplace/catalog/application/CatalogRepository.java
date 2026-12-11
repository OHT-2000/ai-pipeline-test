package com.marketplace.catalog.application;

import com.marketplace.catalog.domain.ListingSearchCriteria;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogRepository {

    List<ListingRow> search(ListingSearchCriteria criteria, int offset, int limit);

    long count(ListingSearchCriteria criteria);

    /** Reachable by direct link for ACTIVE and SOLD listings only (AC-066). */
    Optional<ListingRow> findVisibleById(UUID id);

    List<String> imageKeys(UUID listingId);
}
