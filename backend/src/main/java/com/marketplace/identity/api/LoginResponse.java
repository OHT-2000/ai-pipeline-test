package com.marketplace.identity.api;

public record LoginResponse(UserView user, String accessToken, long expiresInSeconds) {
}
