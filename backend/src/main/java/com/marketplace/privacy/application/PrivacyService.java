package com.marketplace.privacy.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-1302…FR-1305: export, erasure with its grace period, and consent changes. */
@Service
public class PrivacyService {

    private static final Duration GRACE = Duration.ofDays(30);
    private static final Duration EXPORT_WINDOW = Duration.ofHours(24);
    private static final Duration EXPORT_LIFETIME = Duration.ofHours(24);

    private final PrivacyRepository repo;
    private final ObjectMapper json;
    private final Clock clock;

    public PrivacyService(PrivacyRepository repo, ObjectMapper json, Clock clock) {
        this.repo = repo;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public Result<PrivacyViews.ExportAccepted> requestExport(UUID userId) {
        Instant now = clock.instant();
        Optional<Instant> last = repo.lastExportAt(userId);
        if (last.isPresent() && last.get().isAfter(now.minus(EXPORT_WINDOW))) {
            return Result.err(DomainError.of(ErrorCodes.EXPORT_THROTTLED,
                    "An export was produced in the last 24 hours"));
        }
        byte[] archive = zip(repo.exportPayload(userId));
        UUID id = repo.insertExport(userId, archive, now.plus(EXPORT_LIFETIME));
        repo.writeAudit(userId, "PRIVACY_EXPORT_REQUESTED", "USER", userId, "{}");
        return Result.ok(new PrivacyViews.ExportAccepted(id, "REQUESTED"));
    }

    /** AC-141: only the owner may download, and only while the link lives. */
    public Result<byte[]> download(UUID userId, UUID requestId) {
        Optional<PrivacyRepository.RequestRow> found = repo.find(requestId);
        if (found.isEmpty() || !found.get().userId().equals(userId)
                || !"EXPORT".equals(found.get().requestType())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The export does not exist"));
        }
        PrivacyRepository.RequestRow row = found.get();
        if (row.archiveExpiresAt() == null || row.archiveExpiresAt().isBefore(clock.instant())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The export link has expired"));
        }
        return Result.ok(row.archive());
    }

    public List<PrivacyViews.RequestView> requests(UUID userId) {
        return repo.listForUser(userId).stream().map(PrivacyViews.RequestView::from).toList();
    }

    @Transactional
    public Result<PrivacyViews.ErasureAccepted> requestErasure(UUID userId) {
        if (repo.openErasure(userId).isPresent()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "An erasure request is already open"));
        }
        Instant graceEndsAt = clock.instant().plus(GRACE);
        UUID id = repo.insertErasure(userId, graceEndsAt);
        repo.revokeSessions(userId);
        repo.writeAudit(userId, "PRIVACY_ERASURE_REQUESTED", "USER", userId,
                "{\"graceEndsAt\":\"" + graceEndsAt + "\"}");
        return Result.ok(new PrivacyViews.ErasureAccepted(id, "REQUESTED", graceEndsAt));
    }

    @Transactional
    public Result<PrivacyViews.AccountStatus> cancelErasure(UUID userId) {
        Optional<PrivacyRepository.RequestRow> open = repo.openErasure(userId);
        if (open.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "There is no erasure request to cancel"));
        }
        PrivacyRepository.RequestRow row = open.get();
        if (row.graceEndsAt() != null && !row.graceEndsAt().isAfter(clock.instant())) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "The grace period has ended and the account cannot be restored"));
        }
        repo.markStatus(row.id(), "CANCELLED", clock.instant(), null);
        repo.restoreAccount(userId);
        repo.writeAudit(userId, "PRIVACY_ERASURE_CANCELLED", "USER", userId, "{}");
        return Result.ok(new PrivacyViews.AccountStatus("ACTIVE"));
    }

    public List<PrivacyViews.RequestView> allRequests(int offset, int limit) {
        return repo.listAll(offset, limit).stream().map(PrivacyViews.RequestView::from).toList();
    }

    public long countRequests() {
        return repo.countAll();
    }

    private byte[] zip(Map<String, Object> payload) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("export.json"));
                zip.write(json.writerWithDefaultPrettyPrinter().writeValueAsBytes(payload));
                zip.closeEntry();
            }
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not build the export archive", e);
        }
    }

}
