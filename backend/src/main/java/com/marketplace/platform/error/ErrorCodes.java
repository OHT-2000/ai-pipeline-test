package com.marketplace.platform.error;

import java.util.Arrays;
import java.util.Optional;
import org.springframework.http.HttpStatus;

/**
 * Stable machine codes exposed to clients. Every constant must also appear in
 * specifications/contracts/error-codes.md; {@code ErrorCatalogueTest} enforces that.
 */
public enum ErrorCodes {

    VALIDATION_FAILED("MARKETPLACE_VALIDATION_FAILED", HttpStatus.BAD_REQUEST, "Validation failed"),
    NOT_FOUND("MARKETPLACE_NOT_FOUND", HttpStatus.NOT_FOUND, "Resource not found"),
    METHOD_NOT_ALLOWED("MARKETPLACE_METHOD_NOT_ALLOWED", HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    PAYLOAD_TOO_LARGE("MARKETPLACE_PAYLOAD_TOO_LARGE", HttpStatus.PAYLOAD_TOO_LARGE, "Payload too large"),
    INTERNAL_ERROR("MARKETPLACE_INTERNAL_ERROR", HttpStatus.INTERNAL_SERVER_ERROR, "Internal error"),
    DEPENDENCY_UNAVAILABLE("MARKETPLACE_DEPENDENCY_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE,
            "Dependency unavailable");

    private final String code;
    private final HttpStatus status;
    private final String title;

    ErrorCodes(String code, HttpStatus status, String title) {
        this.code = code;
        this.status = status;
        this.title = title;
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public static Optional<ErrorCodes> byCode(String code) {
        return Arrays.stream(values()).filter(candidate -> candidate.code.equals(code)).findFirst();
    }
}
