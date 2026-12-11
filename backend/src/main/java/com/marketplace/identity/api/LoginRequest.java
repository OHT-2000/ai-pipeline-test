package com.marketplace.identity.api;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank String email, String password) {
}
