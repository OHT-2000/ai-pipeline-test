package com.marketplace.banner.application;

import com.marketplace.banner.domain.Banner;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-1101…FR-1106: schedule, serve and count banners without tracking anyone. */
@Service
public class BannerService {

    public record Request(String title, UUID mediaId, String imageUrl, String altText, String targetUrl,
                          String slot, Instant startsAt, Instant endsAt, Boolean active) {
    }

    private final BannerRepository repo;
    private final Clock clock;

    public BannerService(BannerRepository repo, Clock clock) {
        this.repo = repo;
        this.clock = clock;
    }

    @Transactional
    public Result<BannerViews.AdminBanner> create(Request request, UUID actor) {
        Optional<DomainError> invalid = validate(request);
        if (invalid.isPresent()) {
            return Result.err(invalid.get());
        }
        Banner draft = new Banner(UUID.randomUUID(), request.title().trim(), request.mediaId(),
                request.imageUrl(), request.altText(), request.targetUrl(),
                Banner.Slot.parse(request.slot()).orElseThrow().name(), request.startsAt(), request.endsAt(),
                request.active() == null || request.active(), 1, clock.instant(), null);
        UUID id = repo.insert(draft, actor);
        return Result.ok(BannerViews.AdminBanner.from(repo.find(id).orElseThrow()));
    }

    @Transactional
    public Result<BannerViews.AdminBanner> update(UUID id, Request request, Integer version) {
        Optional<DomainError> invalid = validate(request);
        if (invalid.isPresent()) {
            return Result.err(invalid.get());
        }
        Optional<Banner> found = repo.findForUpdate(id);
        if (found.isEmpty() || found.get().deletedAt() != null) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The banner does not exist"));
        }
        Banner current = found.get();
        if (version == null || version != current.version()) {
            return Result.err(DomainError.of(ErrorCodes.VERSION_CONFLICT, "The banner changed since you loaded it"));
        }
        Banner next = new Banner(current.id(), request.title().trim(), request.mediaId(), request.imageUrl(),
                request.altText(), request.targetUrl(), Banner.Slot.parse(request.slot()).orElseThrow().name(),
                request.startsAt(), request.endsAt(),
                request.active() == null ? current.active() : request.active(), current.version() + 1,
                current.createdAt(), null);
        if (!repo.update(next, current.version())) {
            return Result.err(DomainError.of(ErrorCodes.VERSION_CONFLICT, "The banner changed since you loaded it"));
        }
        return Result.ok(BannerViews.AdminBanner.from(repo.find(id).orElseThrow()));
    }

    @Transactional
    public Result<Boolean> delete(UUID id) {
        Optional<Banner> found = repo.findForUpdate(id);
        if (found.isEmpty() || found.get().deletedAt() != null) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The banner does not exist"));
        }
        repo.softDelete(id);
        return Result.ok(Boolean.TRUE);
    }

    public List<BannerViews.AdminBanner> listAdmin(Boolean active, int offset, int limit) {
        return repo.listAdmin(active, offset, limit).stream().map(BannerViews.AdminBanner::from).toList();
    }

    public long countAdmin(Boolean active) {
        return repo.countAdmin(active);
    }

    public List<BannerViews.PublicBanner> serve(String slot) {
        if (slot == null || Banner.Slot.parse(slot).isEmpty()) {
            return List.of();
        }
        return repo.serveFor(slot, clock.instant()).map(banner -> List.of(BannerViews.PublicBanner.from(banner)))
                .orElseGet(List::of);
    }

    @Transactional
    public Result<Boolean> impression(UUID id) {
        Optional<Banner> found = repo.find(id);
        if (found.isEmpty() || found.get().deletedAt() != null) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The banner does not exist"));
        }
        repo.countImpression(id, LocalDate.now(clock));
        return Result.ok(Boolean.TRUE);
    }

    @Transactional
    public Result<String> click(UUID id) {
        Optional<Banner> found = repo.find(id);
        if (found.isEmpty() || found.get().deletedAt() != null) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The banner does not exist"));
        }
        repo.countClick(id, LocalDate.now(clock));
        return Result.ok(found.get().targetUrl());
    }

    /** AC-125: a soft-deleted banner keeps its history, so the statistics stay readable. */
    public Result<List<BannerViews.StatView>> stats(UUID id, LocalDate from, LocalDate to) {
        Optional<Banner> found = repo.find(id);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The banner does not exist"));
        }
        LocalDate start = from == null ? LocalDate.now(clock).minusDays(29) : from;
        LocalDate end = to == null ? LocalDate.now(clock) : to;
        return Result.ok(repo.stats(id, start, end).stream()
                .map(row -> new BannerViews.StatView(row.day(), row.impressions(), row.clicks())).toList());
    }

    /** AC-124: an insecure target, a short alt text or a bad window is refused before storage. */
    private Optional<DomainError> validate(Request request) {
        if (request == null) {
            return Optional.of(DomainError.validation("A banner body is required", List.<FieldViolation>of()));
        }
        if (request.title() == null || request.title().isBlank()) {
            return Optional.of(DomainError.validation("A title is required", List.of(new FieldViolation("title", "invalid"))));
        }
        if (request.altText() == null || request.altText().trim().length() < 5) {
            return Optional.of(DomainError.validation("The alt text must be at least 5 characters",
                    List.of(new FieldViolation("altText", "too short"))));
        }
        if (request.targetUrl() == null || !request.targetUrl().startsWith("https://")) {
            return Optional.of(DomainError.validation("The target URL must use https",
                    List.of(new FieldViolation("targetUrl", "must start with https://"))));
        }
        if (request.imageUrl() == null || request.imageUrl().isBlank()) {
            return Optional.of(DomainError.validation("An image is required", List.of(new FieldViolation("imageUrl", "invalid"))));
        }
        if (Banner.Slot.parse(request.slot()).isEmpty()) {
            return Optional.of(DomainError.validation("Unknown slot", List.of(new FieldViolation("slot", "invalid"))));
        }
        if (request.startsAt() == null || request.endsAt() == null
                || !request.endsAt().isAfter(request.startsAt())) {
            return Optional.of(DomainError.validation("The window must end after it starts",
                    List.of(new FieldViolation("startsAt", "invalid"), new FieldViolation("endsAt", "invalid"))));
        }
        return Optional.empty();
    }
}
