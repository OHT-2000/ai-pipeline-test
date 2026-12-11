package com.marketplace.selling.api;

import java.util.UUID;

public record AttachImageRequest(UUID mediaId, Boolean primary) {
}
