package com.marketplace.selling.application;

import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingImage;
import com.marketplace.selling.domain.ListingStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ListingRepository {

    Listing insert(Listing listing);

    Optional<Listing> findById(UUID id);

    /** RULE-508: returns false when the row was changed by someone else. */
    boolean update(Listing listing, int expectedVersion);

    void delete(UUID id);

    List<Listing> findBySeller(UUID sellerId, ListingStatus status, int offset, int limit);

    long countBySeller(UUID sellerId, ListingStatus status);

    List<ListingImage> imagesOf(UUID listingId);

    int imageCount(UUID listingId);

    ListingImage addImage(UUID listingId, UUID mediaId, boolean primary);

    void removeImage(UUID listingId, UUID imageId);

    void writeRevision(UUID listingId, UUID actorId, String changeSummary, String snapshotJson);
}
