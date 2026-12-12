package com.marketplace.moderation.application;

import com.marketplace.moderation.domain.ModerationAction;
import com.marketplace.moderation.domain.Report;
import java.time.Instant;
import java.util.UUID;

public final class ModerationViews {

    public record ReportView(UUID id, UUID listingId, String listingTitle, UUID reporterId,
                             String reporterName, String reasonCode, String details, String status,
                             Instant createdAt, Instant resolvedAt, String resolutionNotes) {

        public static ReportView from(Report report) {
            return new ReportView(report.id(), report.listingId(), report.listingTitle(), report.reporterId(),
                    report.reporterName(), report.reasonCode(), report.details(), report.status(),
                    report.createdAt(), report.resolvedAt(), report.resolutionNotes());
        }
    }

    public record ActionView(UUID id, UUID actorId, String actorName, String action, String targetType,
                             UUID targetId, String reasonCode, String notes, Instant createdAt) {

        public static ActionView from(ModerationAction action) {
            return new ActionView(action.id(), action.actorId(), action.actorName(), action.action(),
                    action.targetType(), action.targetId(), action.reasonCode(), action.notes(),
                    action.createdAt());
        }
    }

    public record ListingState(UUID listingId, String status) {
    }

    public record UserState(UUID userId, String status) {
    }

    private ModerationViews() {
    }
}
