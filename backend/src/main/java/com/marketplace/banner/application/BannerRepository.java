package com.marketplace.banner.application;

import com.marketplace.banner.domain.Banner;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BannerRepository {

    record StatRow(LocalDate day, int impressions, int clicks) {
    }

    UUID insert(Banner banner, UUID createdBy);

    Optional<Banner> find(UUID id);

    Optional<Banner> findForUpdate(UUID id);

    boolean update(Banner banner, int expectedVersion);

    void softDelete(UUID id);

    List<Banner> listAdmin(Boolean active, int offset, int limit);

    long countAdmin(Boolean active);

    /** AC-122: at most one banner per slot. */
    Optional<Banner> serveFor(String slot, Instant now);

    void countImpression(UUID bannerId, LocalDate day);

    void countClick(UUID bannerId, LocalDate day);

    List<StatRow> stats(UUID bannerId, LocalDate from, LocalDate to);
}
