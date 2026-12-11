package com.marketplace.identity.api;

import jakarta.validation.constraints.NotBlank;

public record PasswordResetConfirmRequest(@NotBlank String token, String newPassword) {
}
