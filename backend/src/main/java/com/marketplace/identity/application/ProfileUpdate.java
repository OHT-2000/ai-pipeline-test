package com.marketplace.identity.application;

public record ProfileUpdate(String displayName, String phone, String city, Boolean contactSharingEnabled) {
}
