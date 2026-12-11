package com.marketplace.selling.application;

import java.time.Instant;
import java.util.UUID;

public record UploadIntent(UUID mediaId, String objectKey, String uploadUrl, Instant expiresAt) {
}
