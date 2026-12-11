package com.marketplace.identity.api;

public record AuthResponse(UserView user, String accessToken) {
}
