package com.marketplace.identity.domain;

/** Base role USER is implicit for every account; MODERATOR and ADMIN are stored grants. */
public enum Role {
    USER,
    MODERATOR,
    ADMIN
}
