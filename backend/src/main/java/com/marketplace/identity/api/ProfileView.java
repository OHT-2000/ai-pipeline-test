package com.marketplace.identity.api;

import com.marketplace.identity.application.Profile;
import java.time.Instant;
import java.util.List;

public record ProfileView(
        UserView user,
        String phone,
        String city,
        boolean contactSharingEnabled,
        Instant createdAt,
        List<ConsentView> consents) {

    public static ProfileView from(Profile profile) {
        return new ProfileView(UserView.from(profile.user()), profile.phone(), profile.city(),
                profile.contactSharingEnabled(), profile.createdAt(),
                profile.consents().stream()
                        .map(consent -> new ConsentView(consent.type().name(), consent.documentVersion(),
                                consent.grantedAt()))
                        .toList());
    }

    public record ConsentView(String type, String documentVersion, Instant grantedAt) {
    }
}
