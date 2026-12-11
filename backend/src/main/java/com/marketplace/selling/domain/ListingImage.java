package com.marketplace.selling.domain;

import java.util.UUID;

public record ListingImage(UUID id, UUID mediaId, int position, boolean primary) {
}
