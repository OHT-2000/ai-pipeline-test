package com.marketplace.trading.application;

import com.marketplace.platform.money.Money;
import java.util.UUID;

public record SaleCompleted(UUID orderId, UUID listingId, Money amount) {
}
