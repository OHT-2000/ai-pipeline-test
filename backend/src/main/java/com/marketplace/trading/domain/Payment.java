package com.marketplace.trading.domain;

import java.time.Instant;

/** The simulated capture that settles an order (Q-003: always succeeds, no refunds). */
public record Payment(String provider, String status, String reference, Instant capturedAt) {
}
