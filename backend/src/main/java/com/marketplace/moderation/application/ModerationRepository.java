package com.marketplace.moderation.application;

import com.marketplace.moderation.domain.ModerationAction;
import com.marketplace.moderation.domain.Report;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModerationRepository {

    record ListingTarget(UUID id, UUID sellerId, String status, String saleMode, Instant auctionEndsAt) {
    }

    record UserTarget(UUID id, String status, boolean staff) {
    }

    Optional<ListingTarget> lockListing(UUID listingId);

    boolean reportExists(UUID listingId, UUID reporterId);

    UUID insertReport(UUID listingId, UUID reporterId, String reasonCode, String details);

    Optional<Report> findReport(UUID reportId);

    void resolveReport(UUID reportId, String status, UUID resolvedBy, String notes, Instant at);

    List<Report> listReports(String status, int offset, int limit);

    long countReports(String status);

    void setListingStatus(UUID listingId, String status);

    Optional<UserTarget> lockUser(UUID userId);

    void setUserStatus(UUID userId, String status);

    void revokeRefreshTokens(UUID userId);

    void recordAction(UUID actorId, String action, String targetType, UUID targetId, String reasonCode,
                      String notes);

    List<ModerationAction> listActions(String targetType, UUID targetId, int offset, int limit);

    long countActions(String targetType, UUID targetId);
}
