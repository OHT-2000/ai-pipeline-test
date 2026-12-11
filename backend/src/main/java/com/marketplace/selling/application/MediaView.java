package com.marketplace.selling.application;

import java.util.UUID;

public record MediaView(UUID mediaId, String status, String contentType, Long byteSize, Integer width,
                        Integer height, String previewUrl) {
}
