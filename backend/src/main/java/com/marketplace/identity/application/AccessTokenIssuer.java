package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import java.time.Instant;

public interface AccessTokenIssuer {

    IssuedToken issue(Account account, Instant now);

    record IssuedToken(String token, long expiresInSeconds) {
    }
}
