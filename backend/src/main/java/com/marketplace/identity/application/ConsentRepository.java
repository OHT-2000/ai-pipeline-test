package com.marketplace.identity.application;

import com.marketplace.identity.domain.ConsentType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ConsentRepository {

    void grant(UUID userId, ConsentType type, String documentVersion, String source);

    void revoke(UUID userId, ConsentType type, Instant at);

    List<ConsentView> activeFor(UUID userId);

    record ConsentView(ConsentType type, String documentVersion, Instant grantedAt) {
    }
}
