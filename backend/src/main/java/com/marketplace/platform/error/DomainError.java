package com.marketplace.platform.error;

import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;

/**
 * A predictable business rejection. The HTTP status is derived from the registered code so a code can
 * never be paired with an inconsistent status.
 */
public record DomainError(String code, String message, List<FieldViolation> violations) {

    public DomainError {
        violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public static DomainError of(ErrorCodes error, String message) {
        return new DomainError(error.code(), message, List.of());
    }

    public static DomainError validation(String message, List<FieldViolation> violations) {
        return new DomainError(ErrorCodes.VALIDATION_FAILED.code(), message, violations);
    }

    /** 422 with the unmet prerequisites listed in {@code errors[]} (RULE-504). */
    public static DomainError unprocessable(ErrorCodes error, String message, List<FieldViolation> violations) {
        return new DomainError(error.code(), message, violations);
    }

    public HttpStatus status() {
        return ErrorCodes.byCode(code).map(ErrorCodes::status).orElse(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    public String title() {
        return ErrorCodes.byCode(code).map(ErrorCodes::title).orElse("Error");
    }

    public Optional<ErrorCodes> registeredCode() {
        return ErrorCodes.byCode(code);
    }
}
