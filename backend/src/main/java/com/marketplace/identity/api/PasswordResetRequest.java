package com.marketplace.identity.api;

import jakarta.validation.constraints.NotBlank;

public record PasswordResetRequest(@NotBlank String email) {
}
