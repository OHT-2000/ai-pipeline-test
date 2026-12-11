package com.marketplace.identity.application;

import com.marketplace.identity.application.AuthResult.AuthUser;
import com.marketplace.identity.application.ConsentRepository.ConsentView;
import java.time.Instant;
import java.util.List;

public record Profile(
        AuthUser user,
        String phone,
        String city,
        boolean contactSharingEnabled,
        Instant createdAt,
        List<ConsentView> consents) {
}
