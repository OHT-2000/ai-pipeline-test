package com.marketplace.access.application;

import com.marketplace.identity.application.AccountRepository;
import com.marketplace.identity.application.AuditLog;
import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.identity.domain.Role;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.Result;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** FR-404/FR-405 + RULE-402: revocation with last-admin protection and an audit row. */
@Service
public class RevokeRole {

    private final RoleRepository roles;
    private final RoleResolver resolver;
    private final AccountRepository accounts;
    private final AuditLog auditLog;

    public RevokeRole(RoleRepository roles, RoleResolver resolver, AccountRepository accounts, AuditLog auditLog) {
        this.roles = roles;
        this.resolver = resolver;
        this.accounts = accounts;
        this.auditLog = auditLog;
    }

    public Result<UserSummary> handle(AuthenticatedUser actor, UUID targetId, String roleName, String correlationId) {
        if (!actor.hasRole(Role.ADMIN)) {
            return Result.err(DomainError.of(ErrorCodes.FORBIDDEN, "Only an administrator can change roles"));
        }
        Optional<Role> parsed = GrantRole.parse(roleName);
        if (parsed.isEmpty()) {
            return Result.err(DomainError.validation("The role is not assignable",
                    List.of(new FieldViolation("role", "must be MODERATOR or ADMIN"))));
        }
        Role role = parsed.get();
        if (actor.id().equals(targetId)) {
            return Result.err(DomainError.of(ErrorCodes.SELF_ROLE_CHANGE, "You cannot change your own roles"));
        }
        Optional<Account> target = accounts.findById(targetId);
        if (target.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The user does not exist"));
        }
        if (!roles.rolesOf(targetId).contains(role)) {
            return Result.ok(summary(target.get()));
        }
        if (role == Role.ADMIN && roles.countActiveHolders(Role.ADMIN) <= 1) {
            return Result.err(DomainError.of(ErrorCodes.LAST_ADMIN, "The last administrator cannot be demoted"));
        }
        roles.revoke(targetId, role);
        resolver.invalidate(targetId);
        auditLog.record(new AuditLog.Event(actor.id(), "ROLE_REVOKED", "app_user", targetId,
                Map.of("role", role.name()), correlationId));
        return Result.ok(summary(accounts.findById(targetId).orElse(target.get())));
    }

    private UserSummary summary(Account account) {
        return new UserSummary(account.id(), account.email(), account.displayName(), account.roles(),
                account.status(), account.createdAt(), null);
    }
}
