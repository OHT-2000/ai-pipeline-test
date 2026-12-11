package com.marketplace.identity.application;

public interface Mailer {

    void sendPasswordReset(String email, String rawToken);
}
