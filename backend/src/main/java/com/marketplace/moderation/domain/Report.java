package com.marketplace.moderation.domain;

import java.time.Instant;
import java.util.UUID;

public record Report(UUID id, UUID listingId, String listingTitle, UUID reporterId, String reporterName,
                     String reasonCode, String details, String status, Instant createdAt, Instant resolvedAt,
                     String resolutionNotes) {
}
