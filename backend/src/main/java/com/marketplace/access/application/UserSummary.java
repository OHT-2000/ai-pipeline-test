package com.marketplace.access.application;

import com.marketplace.identity.domain.AccountStatus;
import com.marketplace.identity.domain.Role;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record UserSummary(
        UUID id,
        String email,
        String displayName,
        Set<Role> roles,
        AccountStatus status,
        Instant createdAt,
        Instant lastLoginAt) {
}
