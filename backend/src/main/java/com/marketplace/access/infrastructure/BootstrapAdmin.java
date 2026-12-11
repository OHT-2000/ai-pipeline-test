package com.marketplace.access.infrastructure;

import com.marketplace.access.application.RoleRepository;
import com.marketplace.identity.application.AccountRepository;
import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.Role;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * The first administrator cannot be created through the API (FR-405 blocks self-changes), so an operator
 * seeds it: set {@code app.bootstrap-admin-email} to an existing account and start the application once.
 * The grant is idempotent and audited by the grant itself.
 */
@Component
public class BootstrapAdmin implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(BootstrapAdmin.class);

    private final String email;
    private final AccountRepository accounts;
    private final RoleRepository roles;

    public BootstrapAdmin(@Value("${app.bootstrap-admin-email:}") String email, AccountRepository accounts,
                          RoleRepository roles) {
        this.email = email;
        this.accounts = accounts;
        this.roles = roles;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email == null || email.isBlank()) {
            return;
        }
        Optional<Account> account = accounts.findByEmail(email);
        if (account.isEmpty()) {
            LOG.warn("Bootstrap admin {} does not exist yet; register the account and restart", email);
            return;
        }
        if (roles.rolesOf(account.get().id()).contains(Role.ADMIN)) {
            return;
        }
        roles.grant(account.get().id(), Role.ADMIN, account.get().id());
        LOG.info("Bootstrap admin role granted to {}", email);
    }
}
