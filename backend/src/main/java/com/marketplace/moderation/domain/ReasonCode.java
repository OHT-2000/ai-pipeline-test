package com.marketplace.moderation.domain;

import java.util.Optional;

public enum ReasonCode {
    PROHIBITED_ITEM,
    FRAUD,
    MISLEADING,
    OFFENSIVE,
    SPAM,
    OTHER;

    public static Optional<ReasonCode> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        for (ReasonCode code : values()) {
            if (code.name().equals(value)) {
                return Optional.of(code);
            }
        }
        return Optional.empty();
    }
}
