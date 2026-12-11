package com.marketplace.identity.application;

public record RegisterCommand(
        String email,
        String password,
        String displayName,
        String phone,
        String city,
        boolean acceptedTerms,
        boolean acceptedPrivacy,
        boolean marketingOptIn,
        String termsVersion,
        String privacyVersion) {
}
