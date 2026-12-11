package com.marketplace.identity.api;

import com.marketplace.identity.application.AuthResult.AuthUser;
import java.util.List;
import java.util.UUID;

public record UserView(UUID id, String email, String displayName, List<String> roles, String status) {

    public static UserView from(AuthUser user) {
        return new UserView(user.id(), user.email(), user.displayName(),
                user.roles().stream().map(Enum::name).sorted().toList(), user.status().name());
    }
}
