package com.marketplace.catalog.domain;

import java.util.UUID;

public record SellerSummary(UUID id, String displayName, String city, SellerContact contact) {
}
