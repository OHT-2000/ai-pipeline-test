package com.marketplace.identity.application;

import com.marketplace.platform.error.Result;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetProfile {

    private final AccountRepository accounts;
    private final ConsentRepository consents;

    public GetProfile(AccountRepository accounts, ConsentRepository consents) {
        this.accounts = accounts;
        this.consents = consents;
    }

    public Result<Profile> handle(UUID userId) {
        return ProfileQueries.load(accounts, consents, userId);
    }
}
