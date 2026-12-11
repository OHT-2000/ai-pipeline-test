package com.marketplace.access.application;

import com.marketplace.identity.domain.AccountStatus;
import com.marketplace.identity.domain.Role;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface RoleRepository {

    Set<Role> rolesOf(UUID userId);

    void grant(UUID userId, Role role, UUID grantedBy);

    void revoke(UUID userId, Role role);

    long countActiveHolders(Role role);

    List<UserSummary> search(String query, Role role, AccountStatus status, int offset, int limit);

    long count(String query, Role role, AccountStatus status);
}
