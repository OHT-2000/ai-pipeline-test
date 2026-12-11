package com.marketplace.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email String email,
        String password,
        @NotBlank @Size(max = 80) String displayName,
        String phone,
        String city,
        boolean acceptedTerms,
        boolean acceptedPrivacy,
        Boolean marketingOptIn,
        String termsVersion,
        String privacyVersion) {
}
