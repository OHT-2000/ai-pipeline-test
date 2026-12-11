package com.marketplace.inquiry.domain;

import java.util.Optional;

/** RULE-903: a message is plain text, never markup, and at most two thousand characters. */
public final class MessagePolicy {

    public static final int MAX_LENGTH = 2000;

    private MessagePolicy() {
    }

    public static Optional<String> validate(String body) {
        if (body == null || body.isBlank()) {
            return Optional.of("The message cannot be empty");
        }
        String trimmed = body.trim();
        if (trimmed.length() > MAX_LENGTH) {
            return Optional.of("The message cannot be longer than " + MAX_LENGTH + " characters");
        }
        if (trimmed.indexOf('<') >= 0 || trimmed.indexOf('>') >= 0) {
            return Optional.of("The message cannot contain HTML");
        }
        return Optional.empty();
    }
}
