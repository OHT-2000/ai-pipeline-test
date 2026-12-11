package com.marketplace.identity.domain;

import java.util.Set;
import java.util.UUID;

/** Principal extracted from a verified access token. */
public record AuthenticatedUser(UUID id, String email, Set<Role> roles) {

    public boolean hasRole(Role role) {
        return role == Role.USER || roles.contains(role);
    }
}
