package com.marketplace.selling.application;

import java.util.UUID;

public record Category(UUID id, String slug, String name) {
}
