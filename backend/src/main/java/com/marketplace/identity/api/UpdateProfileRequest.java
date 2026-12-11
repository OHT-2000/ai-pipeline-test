package com.marketplace.identity.api;

public record UpdateProfileRequest(String displayName, String phone, String city, Boolean contactSharingEnabled) {
}
