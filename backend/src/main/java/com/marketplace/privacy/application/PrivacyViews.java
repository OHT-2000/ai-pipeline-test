package com.marketplace.privacy.application;

import java.time.Instant;
import java.util.UUID;

public final class PrivacyViews {

    public record RequestView(UUID requestId, String type, String status, Instant createdAt,
                              Instant completedAt, Instant graceEndsAt, String reason) {

        public static RequestView from(PrivacyRepository.RequestRow row) {
            return new RequestView(row.id(), row.requestType(), row.status(), row.createdAt(),
                    row.completedAt(), row.graceEndsAt(), row.reason());
        }
    }

    public record ExportAccepted(UUID requestId, String status) {
    }

    public record ErasureAccepted(UUID requestId, String status, Instant graceEndsAt) {
    }

    public record AccountStatus(String status) {
    }

    public record JobResult(int processed, int failed) {
    }

    private PrivacyViews() {
    }
}
