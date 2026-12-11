package com.marketplace.identity.domain;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Identity aggregate root. Framework-free on purpose (NFR-005). */
public record Account(
        UUID id,
        String email,
        String passwordHash,
        String displayName,
        String phone,
        String city,
        boolean contactSharingEnabled,
        AccountStatus status,
        Set<Role> roles,
        Instant createdAt,
        Instant updatedAt) {

    /** RULE-309: which accounts may sign in at all. */
    public Optional<DomainError> signInRejection() {
        return switch (status) {
            case ACTIVE -> Optional.empty();
            case SUSPENDED -> Optional.of(DomainError.of(ErrorCodes.ACCOUNT_SUSPENDED,
                    "This account is suspended"));
            case PENDING_DELETION -> Optional.of(DomainError.of(ErrorCodes.ACCOUNT_PENDING_DELETION,
                    "This account is scheduled for deletion; cancel the deletion first"));
            case DELETED -> Optional.of(DomainError.of(ErrorCodes.INVALID_CREDENTIALS,
                    "Invalid email or password"));
        };
    }

    public boolean hasRole(Role role) {
        return role == Role.USER || roles.contains(role);
    }
}
