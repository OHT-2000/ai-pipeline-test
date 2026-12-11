package com.marketplace.identity.api;

public record ChangePasswordRequest(String currentPassword, String newPassword) {
}
