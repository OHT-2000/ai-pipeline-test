package com.marketplace.identity.application;

import java.time.Instant;
import java.util.UUID;

public interface LoginAttemptRepository {

    void record(UUID userId, String emailHash, String ipHash, boolean success, Instant at);

    int countFailuresSince(String emailHash, Instant since);
}
