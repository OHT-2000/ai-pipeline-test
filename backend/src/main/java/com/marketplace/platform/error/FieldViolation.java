package com.marketplace.platform.error;

/** One invalid field or prerequisite, rendered inside a problem document's {@code errors} array. */
public record FieldViolation(String field, String message) {
}
