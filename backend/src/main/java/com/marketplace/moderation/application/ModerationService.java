package com.marketplace.moderation.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.moderation.domain.ReasonCode;
import com.marketplace.moderation.domain.Report;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-1001…FR-1007: report, decide, and leave exactly one audit row per decision. */
@Service
public class ModerationService {

    private final ModerationRepository repo;
    private final Clock clock;

    public ModerationService(ModerationRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    @Transactional
    public Result<ModerationViews.ReportView> report(UUID listingId, String reason, String details,
                                                     AuthenticatedUser reporter) {
        Optional<ReasonCode> code = ReasonCode.parse(reason);
        if (code.isEmpty()) {
            return Result.err(DomainError.validation("Unknown reason code", java.util.List.of()));
        }
        Optional<ModerationRepository.ListingTarget> found = repo.lockListing(listingId);
        if (found.isEmpty() || !"ACTIVE".equals(found.get().status())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        if (found.get().sellerId().equals(reporter.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_MODERATION, "You cannot report your own listing"));
        }
        if (repo.reportExists(listingId, reporter.id())) {
            return Result.err(DomainError.of(ErrorCodes.DUPLICATE_REPORT, "You already reported this listing"));
        }
        UUID id = repo.insertReport(listingId, reporter.id(), code.get().name(), details);
        return Result.ok(ModerationViews.ReportView.from(repo.findReport(id).orElseThrow()));
    }

    @Transactional
    public Result<ModerationViews.ReportView> resolve(UUID reportId, String outcome, String notes,
                                                      AuthenticatedUser actor) {
        if (!"ACTIONED".equals(outcome) && !"DISMISSED".equals(outcome)) {
            return Result.err(DomainError.validation("The outcome must be ACTIONED or DISMISSED",
                    java.util.List.of()));
        }
        Optional<Report> found = repo.findReport(reportId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The report does not exist"));
        }
        if (!"OPEN".equals(found.get().status())) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "The report is already resolved"));
        }
        repo.resolveReport(reportId, outcome, actor.id(), notes, clock.instant());
        repo.recordAction(actor.id(), "RESOLVE", "REPORT", reportId, null, notes);
        return Result.ok(ModerationViews.ReportView.from(repo.findReport(reportId).orElseThrow()));
    }

    @Transactional
    public Result<ModerationViews.ListingState> hide(UUID listingId, String reason, String notes,
                                                     AuthenticatedUser actor) {
        Optional<ReasonCode> code = ReasonCode.parse(reason);
        if (code.isEmpty()) {
            return Result.err(DomainError.validation("Unknown reason code", java.util.List.of()));
        }
        Optional<ModerationRepository.ListingTarget> found = repo.lockListing(listingId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        if (found.get().sellerId().equals(actor.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_MODERATION, "You cannot moderate your own listing"));
        }
        if (!"ACTIVE".equals(found.get().status())) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Only an active listing can be hidden"));
        }
        repo.setListingStatus(listingId, "SUSPENDED");
        repo.recordAction(actor.id(), "HIDE", "LISTING", listingId, code.get().name(), notes);
        return Result.ok(new ModerationViews.ListingState(listingId, "SUSPENDED"));
    }

    @Transactional
    public Result<ModerationViews.ListingState> restore(UUID listingId, String notes, AuthenticatedUser actor) {
        Optional<ModerationRepository.ListingTarget> found = repo.lockListing(listingId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        ModerationRepository.ListingTarget listing = found.get();
        if (!"SUSPENDED".equals(listing.status())) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Only a suspended listing can be restored"));
        }
        boolean auctionOpen = "AUCTION".equals(listing.saleMode()) && listing.auctionEndsAt() != null
                && listing.auctionEndsAt().isAfter(clock.instant());
        boolean auctionOver = "AUCTION".equals(listing.saleMode()) && !auctionOpen;
        String next = auctionOver ? "EXPIRED" : "ACTIVE";
        repo.setListingStatus(listingId, next);
        repo.recordAction(actor.id(), "RESTORE", "LISTING", listingId, null, notes);
        return Result.ok(new ModerationViews.ListingState(listingId, next));
    }

    @Transactional
    public Result<ModerationViews.UserState> suspend(UUID userId, String reason, String notes,
                                                     AuthenticatedUser actor) {
        Optional<ReasonCode> code = ReasonCode.parse(reason);
        if (code.isEmpty()) {
            return Result.err(DomainError.validation("Unknown reason code", java.util.List.of()));
        }
        Optional<ModerationRepository.UserTarget> found = repo.lockUser(userId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The user does not exist"));
        }
        if (userId.equals(actor.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_MODERATION, "You cannot suspend yourself"));
        }
        if (found.get().staff()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Staff accounts cannot be suspended here"));
        }
        if (!"ACTIVE".equals(found.get().status())) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "The user is not active"));
        }
        repo.setUserStatus(userId, "SUSPENDED");
        repo.revokeRefreshTokens(userId);
        repo.recordAction(actor.id(), "SUSPEND", "USER", userId, code.get().name(), notes);
        return Result.ok(new ModerationViews.UserState(userId, "SUSPENDED"));
    }

    @Transactional
    public Result<ModerationViews.UserState> unsuspend(UUID userId, String notes, AuthenticatedUser actor) {
        Optional<ModerationRepository.UserTarget> found = repo.lockUser(userId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The user does not exist"));
        }
        if (!"SUSPENDED".equals(found.get().status())) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION, "The user is not suspended"));
        }
        repo.setUserStatus(userId, "ACTIVE");
        repo.recordAction(actor.id(), "UNSUSPEND", "USER", userId, null, notes);
        return Result.ok(new ModerationViews.UserState(userId, "ACTIVE"));
    }

    public static boolean staff(AuthenticatedUser user) {
        return user.hasRole(com.marketplace.identity.domain.Role.MODERATOR)
                || user.hasRole(com.marketplace.identity.domain.Role.ADMIN);
    }

    /** AC-115: the audit view proves the decision. */
    public Instant now() {
        return clock.instant();
    }
}
