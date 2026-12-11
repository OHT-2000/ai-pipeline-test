package com.marketplace.trading.domain;

import java.util.Optional;

/**
 * RULE-701 and RULE-709: what the next bid must be, and why a submitted amount is refused.
 * Pure functions so the rules can be tested without a database.
 */
public final class BidPolicy {

    private BidPolicy() {
    }

    public record Decision(Outcome outcome, long minimumAcceptableMinor, Long currentHighMinor) {
    }

    public enum Outcome {
        ACCEPTED,
        TOO_LOW,
        OUTBID
    }

    public static long minimumNextBid(Long currentHighMinor, long startPriceMinor, long incrementMinor) {
        return currentHighMinor == null ? startPriceMinor : currentHighMinor + incrementMinor;
    }

    /**
     * An amount equal to the standing high bid means another bidder got there first (RULE-709), while an
     * amount above it but below the increment is simply too low (RULE-701).
     */
    public static Decision decide(long amountMinor, Long currentHighMinor, long startPriceMinor,
                                  long incrementMinor) {
        long minimum = minimumNextBid(currentHighMinor, startPriceMinor, incrementMinor);
        if (currentHighMinor != null && amountMinor <= currentHighMinor) {
            return new Decision(Outcome.OUTBID, minimum, currentHighMinor);
        }
        if (amountMinor < minimum) {
            return new Decision(Outcome.TOO_LOW, minimum, currentHighMinor);
        }
        return new Decision(Outcome.ACCEPTED, minimum, currentHighMinor);
    }

    /** RULE-706: a close only sells when the standing bid reaches the reserve. */
    public static boolean reserveMet(Long currentHighMinor, Long reserveMinor) {
        return currentHighMinor != null && (reserveMinor == null || currentHighMinor >= reserveMinor);
    }

    public static Optional<String> validateWindow(long startPriceMinor, Long reserveMinor, Long buyNowMinor,
                                                  long incrementMinor) {
        if (startPriceMinor <= 0 || incrementMinor <= 0) {
            return Optional.of("The start price and increment must be positive");
        }
        if (reserveMinor != null && reserveMinor < startPriceMinor) {
            return Optional.of("The reserve cannot be below the start price");
        }
        if (buyNowMinor != null && buyNowMinor < startPriceMinor) {
            return Optional.of("The buy-now price cannot be below the start price");
        }
        return Optional.empty();
    }
}
