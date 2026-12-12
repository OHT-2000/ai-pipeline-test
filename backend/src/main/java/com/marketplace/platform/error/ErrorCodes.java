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
    WEAK_PASSWORD("MARKETPLACE_WEAK_PASSWORD", HttpStatus.BAD_REQUEST, "Password too weak"),
    CONSENT_REQUIRED("MARKETPLACE_CONSENT_REQUIRED", HttpStatus.BAD_REQUEST, "Consent required"),
    UNAUTHENTICATED("MARKETPLACE_UNAUTHENTICATED", HttpStatus.UNAUTHORIZED, "Authentication required"),
    INVALID_CREDENTIALS("MARKETPLACE_INVALID_CREDENTIALS", HttpStatus.UNAUTHORIZED, "Invalid credentials"),
    INVALID_REFRESH_TOKEN("MARKETPLACE_INVALID_REFRESH_TOKEN", HttpStatus.UNAUTHORIZED, "Invalid session"),
    FORBIDDEN("MARKETPLACE_FORBIDDEN", HttpStatus.FORBIDDEN, "Forbidden"),
    ACCOUNT_SUSPENDED("MARKETPLACE_ACCOUNT_SUSPENDED", HttpStatus.FORBIDDEN, "Account suspended"),
    ACCOUNT_PENDING_DELETION("MARKETPLACE_ACCOUNT_PENDING_DELETION", HttpStatus.FORBIDDEN, "Account pending deletion"),
    EMAIL_TAKEN("MARKETPLACE_EMAIL_TAKEN", HttpStatus.CONFLICT, "Email already registered"),
    ACCOUNT_LOCKED("MARKETPLACE_ACCOUNT_LOCKED", HttpStatus.LOCKED, "Account locked"),
    SELF_ROLE_CHANGE("MARKETPLACE_SELF_ROLE_CHANGE", HttpStatus.FORBIDDEN, "Self role change refused"),
    LAST_ADMIN("MARKETPLACE_LAST_ADMIN", HttpStatus.CONFLICT, "Last administrator"),
    INVALID_FILTER("MARKETPLACE_INVALID_FILTER", HttpStatus.BAD_REQUEST, "Invalid filter"),
    NOT_OWNER("MARKETPLACE_NOT_OWNER", HttpStatus.FORBIDDEN, "Not the resource owner"),
    MEDIA_NOT_FOUND("MARKETPLACE_MEDIA_NOT_FOUND", HttpStatus.NOT_FOUND, "Media not found"),
    INVALID_PRICE_TERMS("MARKETPLACE_INVALID_PRICE_TERMS", HttpStatus.BAD_REQUEST, "Invalid price terms"),
    INVALID_AUCTION_WINDOW("MARKETPLACE_INVALID_AUCTION_WINDOW", HttpStatus.BAD_REQUEST,
            "Invalid auction window"),
    UNSUPPORTED_IMAGE("MARKETPLACE_UNSUPPORTED_IMAGE", HttpStatus.BAD_REQUEST, "Unsupported image"),
    VERSION_CONFLICT("MARKETPLACE_VERSION_CONFLICT", HttpStatus.CONFLICT, "Version conflict"),
    INVALID_STATE_TRANSITION("MARKETPLACE_INVALID_STATE_TRANSITION", HttpStatus.CONFLICT,
            "Invalid state transition"),
    AUCTION_TERMS_LOCKED("MARKETPLACE_AUCTION_TERMS_LOCKED", HttpStatus.CONFLICT, "Auction terms locked"),
    IMAGE_TOO_LARGE("MARKETPLACE_IMAGE_TOO_LARGE", HttpStatus.PAYLOAD_TOO_LARGE, "Image too large"),
    LISTING_NOT_PUBLISHABLE("MARKETPLACE_LISTING_NOT_PUBLISHABLE", HttpStatus.UNPROCESSABLE_ENTITY,
            "Listing not publishable"),
    IDEMPOTENCY_KEY_REQUIRED("MARKETPLACE_IDEMPOTENCY_KEY_REQUIRED", HttpStatus.BAD_REQUEST,
            "Idempotency-Key required"),
    IDEMPOTENCY_CONFLICT("MARKETPLACE_IDEMPOTENCY_CONFLICT", HttpStatus.CONFLICT, "Idempotency conflict"),
    SELF_BIDDING("MARKETPLACE_SELF_BIDDING", HttpStatus.FORBIDDEN, "Seller cannot bid"),
    BID_TOO_LOW("MARKETPLACE_BID_TOO_LOW", HttpStatus.CONFLICT, "Bid too low"),
    BID_OUTBID("MARKETPLACE_BID_OUTBID", HttpStatus.CONFLICT, "Bid outbid"),
    AUCTION_CLOSED("MARKETPLACE_AUCTION_CLOSED", HttpStatus.CONFLICT, "Auction closed"),
    ALREADY_SOLD("MARKETPLACE_ALREADY_SOLD", HttpStatus.CONFLICT, "Listing already sold"),
    BUY_NOW_UNAVAILABLE("MARKETPLACE_BUY_NOW_UNAVAILABLE", HttpStatus.CONFLICT, "Buy now unavailable"),
    SELF_PURCHASE("MARKETPLACE_SELF_PURCHASE", HttpStatus.FORBIDDEN, "Seller cannot buy"),
    PAYMENT_WINDOW_CLOSED("MARKETPLACE_PAYMENT_WINDOW_CLOSED", HttpStatus.CONFLICT, "Payment window closed"),
    INVALID_MESSAGE("MARKETPLACE_INVALID_MESSAGE", HttpStatus.BAD_REQUEST, "Invalid message"),
    THREAD_CLOSED("MARKETPLACE_THREAD_CLOSED", HttpStatus.CONFLICT, "Thread closed"),
    SELF_MODERATION("MARKETPLACE_SELF_MODERATION", HttpStatus.FORBIDDEN, "Cannot moderate own content"),
    DUPLICATE_REPORT("MARKETPLACE_DUPLICATE_REPORT", HttpStatus.CONFLICT, "Report already open"),
    EXPORT_THROTTLED("MARKETPLACE_EXPORT_THROTTLED", HttpStatus.TOO_MANY_REQUESTS,
            "An export was already produced in the last 24 hours"),
    RATE_LIMITED("MARKETPLACE_RATE_LIMITED", HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded"),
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
