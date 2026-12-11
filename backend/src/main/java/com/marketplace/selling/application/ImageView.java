package com.marketplace.selling.application;

import java.util.UUID;

public record ImageView(UUID id, String previewUrl, boolean primary, Integer width, Integer height) {
}
