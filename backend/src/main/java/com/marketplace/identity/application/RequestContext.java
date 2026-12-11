package com.marketplace.identity.application;

/** Client context used for hashed session metadata and rate limiting. */
public record RequestContext(String ipAddress, String userAgent) {
}
