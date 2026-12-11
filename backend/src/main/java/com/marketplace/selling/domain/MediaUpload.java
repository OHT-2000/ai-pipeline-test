package com.marketplace.selling.domain;

import java.time.Instant;
import java.util.UUID;

public record MediaUpload(UUID id, UUID ownerId, String objectKey, String contentType, long declaredSize,
                          Long actualSize, Integer width, Integer height, String status, UUID listingId,
                          Instant createdAt) {

    public boolean isOwnedBy(UUID userId) {
        return ownerId.equals(userId);
    }

    public boolean isReady() {
        return "READY".equals(status);
    }

    public boolean isAttached() {
        return listingId != null;
    }
}
