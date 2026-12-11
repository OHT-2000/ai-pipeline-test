package com.marketplace.identity.domain;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.FieldViolation;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * RULE-302: at least 12 characters, three of four character classes, and not derived from the email
 * local part.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;

    private PasswordPolicy() {
    }

    public static Optional<DomainError> validate(String password, String email) {
        if (password == null || password.length() < MIN_LENGTH) {
            return reject("must be at least " + MIN_LENGTH + " characters");
        }
        int classes = 0;
        if (password.chars().anyMatch(Character::isLowerCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isUpperCase)) {
            classes++;
        }
        if (password.chars().anyMatch(Character::isDigit)) {
            classes++;
        }
        if (password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch))) {
            classes++;
        }
        if (classes < 3) {
            return reject("must contain at least three of: lower case, upper case, digit, symbol");
        }
        String localPart = email == null ? "" : email.split("@", 2)[0].toLowerCase(Locale.ROOT);
        if (localPart.length() >= 3 && password.toLowerCase(Locale.ROOT).contains(localPart)) {
            return reject("must not contain the email address");
        }
        return Optional.empty();
    }

    private static Optional<DomainError> reject(String message) {
        return Optional.of(new DomainError(ErrorCodes.WEAK_PASSWORD.code(), "The password is too weak",
                List.of(new FieldViolation("password", message))));
    }
}
