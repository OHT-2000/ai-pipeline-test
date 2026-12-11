package com.marketplace.selling.application;

import com.marketplace.selling.domain.MediaUpload;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface MediaRepository {

    MediaUpload insertPending(UUID ownerId, String objectKey, String contentType, long declaredSize, Instant now);

    Optional<MediaUpload> findById(UUID id);

    void markReady(UUID id, long actualSize, int width, int height, Instant now);

    void markRejected(UUID id);

    void delete(UUID id);

    void attach(UUID mediaId, UUID listingId);
}
