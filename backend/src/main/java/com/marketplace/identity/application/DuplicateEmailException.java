package com.marketplace.identity.application;

/** Raised by the adapter when the unique email constraint loses a race. */
public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException(String email, Throwable cause) {
        super("Email already registered: " + email, cause);
    }
}
