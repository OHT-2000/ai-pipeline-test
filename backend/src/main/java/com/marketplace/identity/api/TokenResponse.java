package com.marketplace.identity.api;

public record TokenResponse(String accessToken, long expiresInSeconds) {
}
