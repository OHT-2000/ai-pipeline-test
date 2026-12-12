package com.marketplace.privacy.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PrivacyRepository {

    record RequestRow(UUID id, UUID userId, String requestType, String status, Instant createdAt,
                      Instant completedAt, Instant graceEndsAt, Instant archiveExpiresAt, byte[] archive,
                      String reason) {
    }

    UUID insertExport(UUID userId, byte[] archive, Instant expiresAt);

    UUID insertErasure(UUID userId, Instant graceEndsAt);

    Optional<RequestRow> find(UUID id);

    Optional<RequestRow> openErasure(UUID userId);

    Optional<Instant> lastExportAt(UUID userId);

    List<RequestRow> listForUser(UUID userId);

    List<RequestRow> listAll(int offset, int limit);

    long countAll();

    void markStatus(UUID id, String status, Instant completedAt, String reason);

    void revokeSessions(UUID userId);

    boolean hasOpenObligations(UUID userId);

    void anonymizeUser(UUID userId, String placeholderEmail, Instant now);

    void archiveListings(UUID userId);

    void deleteImages(UUID userId);

    void blankInquiryMessages(UUID userId);

    void writeAudit(UUID actorId, String action, String targetType, UUID targetId, String metadata);

    List<RequestRow> dueErasures(Instant now);

    void restoreAccount(UUID userId);

    void recordConsent(UUID userId, String consentType, boolean granted);

    void setContactSharing(UUID userId, boolean enabled);

    Map<String, Object> exportPayload(UUID userId);

    int purgeRefreshTokens(Instant before);

    int purgeLoginAttempts(Instant before);

    int purgeIdempotencyKeys(Instant before);

    int purgeBannerStats(LocalDate before);
}
