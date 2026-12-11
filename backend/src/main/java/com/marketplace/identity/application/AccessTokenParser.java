package com.marketplace.identity.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import java.util.Optional;

public interface AccessTokenParser {

    Optional<AuthenticatedUser> parse(String token);
}
