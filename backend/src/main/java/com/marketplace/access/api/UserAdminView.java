package com.marketplace.access.api;

import com.marketplace.access.application.UserSummary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserAdminView(UUID id, String email, String displayName, List<String> roles, String status,
                            Instant createdAt, Instant lastLoginAt) {

    public static UserAdminView from(UserSummary user) {
        return new UserAdminView(user.id(), user.email(), user.displayName(),
                user.roles().stream().map(Enum::name).sorted().toList(), user.status().name(),
                user.createdAt(), user.lastLoginAt());
    }
}
