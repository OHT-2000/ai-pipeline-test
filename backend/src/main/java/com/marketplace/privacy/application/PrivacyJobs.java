package com.marketplace.privacy.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-1306…FR-1308: anonymization after the grace period, and the retention sweep. */
@Service
public class PrivacyJobs {

    private static final Logger LOG = LoggerFactory.getLogger(PrivacyJobs.class);
    private static final Duration MAX_DEFERRAL = Duration.ofDays(90);

    private final PrivacyRepository repo;
    private final Clock clock;

    public PrivacyJobs(PrivacyRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    @Transactional
    public PrivacyViews.JobResult anonymizeDue() {
        Instant now = clock.instant();
        int done = 0;
        int failed = 0;
        for (PrivacyRepository.RequestRow row : repo.dueErasures(now)) {
            try {
                boolean capped = row.createdAt().plus(MAX_DEFERRAL).isBefore(now);
                if (repo.hasOpenObligations(row.userId()) && !capped) {
                    repo.markStatus(row.id(), "DEFERRED", null, "open financial obligations");
                    continue;
                }
                repo.anonymizeUser(row.userId(), placeholder(row.userId()), now);
                repo.archiveListings(row.userId());
                repo.deleteImages(row.userId());
                repo.blankInquiryMessages(row.userId());
                repo.markStatus(row.id(), "COMPLETED", now, null);
                repo.writeAudit(row.userId(), "PRIVACY_ANONYMIZED", "USER", row.userId(), "{}");
                done++;
            } catch (RuntimeException e) {
                failed++;
                LOG.warn("Could not anonymize one account; it stays queued for the next run");
            }
        }
        return new PrivacyViews.JobResult(done, failed);
    }

    /** AC-147: the sweep is idempotent, so a second run removes nothing. */
    @Transactional
    public PrivacyViews.JobResult runRetention() {
        Instant now = clock.instant();
        int removed = repo.purgeRefreshTokens(now.minus(Duration.ofDays(30)))
                + repo.purgeLoginAttempts(now.minus(Duration.ofDays(90)))
                + repo.purgeIdempotencyKeys(now.minus(Duration.ofHours(24)))
                + repo.purgeBannerStats(LocalDate.now(clock).minusMonths(24));
        repo.writeAudit(null, "PRIVACY_RETENTION_RUN", "SYSTEM", null,
                "{\"removed\":" + removed + "}");
        return new PrivacyViews.JobResult(removed, 0);
    }

    /** AC-144: the placeholder cannot route mail and cannot be guessed back to a person. */
    static String placeholder(UUID userId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(userId.toString()
                    .getBytes(StandardCharsets.UTF_8));
            return "deleted+" + HexFormat.of().formatHex(digest).substring(0, 16) + "@invalid.invalid";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required", e);
        }
    }
}
