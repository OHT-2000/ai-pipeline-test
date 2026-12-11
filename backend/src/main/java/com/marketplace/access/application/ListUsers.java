package com.marketplace.access.application;

import com.marketplace.identity.domain.AccountStatus;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.identity.domain.Role;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** FR-402: paginated, searchable user listing for administrators. */
@Service
public class ListUsers {

    private static final int MAX_SIZE = 100;

    private final RoleRepository roles;

    public ListUsers(RoleRepository roles) {
        this.roles = roles;
    }

    public Result<PageResult<UserSummary>> handle(AuthenticatedUser actor, String query, String role, String status,
                                                  int page, int size) {
        if (!actor.hasRole(Role.ADMIN)) {
            return Result.err(DomainError.of(ErrorCodes.FORBIDDEN, "Only an administrator can list users"));
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        Optional<Role> roleFilter = role == null || role.isBlank() ? Optional.empty()
                : Optional.of(Role.valueOf(role.trim().toUpperCase(Locale.ROOT)));
        Optional<AccountStatus> statusFilter = status == null || status.isBlank() ? Optional.empty()
                : Optional.of(AccountStatus.valueOf(status.trim().toUpperCase(Locale.ROOT)));
        String search = query == null ? "" : query.trim();

        long total = roles.count(search, roleFilter.orElse(null), statusFilter.orElse(null));
        List<UserSummary> items = roles.search(search, roleFilter.orElse(null), statusFilter.orElse(null),
                (safePage - 1) * safeSize, safeSize);
        return Result.ok(PageResult.of(items, safePage, safeSize, total));
    }
}
