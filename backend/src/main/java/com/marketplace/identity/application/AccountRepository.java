package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {

    Optional<Account> findByEmail(String email);

    Optional<Account> findById(UUID id);

    Account insert(NewAccount account);

    void updateProfile(UUID id, String displayName, String phone, String city, boolean contactSharing, Instant at);

    void updatePassword(UUID id, String passwordHash, Instant at);

    void recordSuccessfulLogin(UUID id, Instant at);

    record NewAccount(String email, String passwordHash, String displayName, String phone, String city) {
    }
}
