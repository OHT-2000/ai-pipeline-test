package com.marketplace.catalog.application;

import com.marketplace.catalog.domain.BidView;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Public bid history with masked bidders (RULE-602). Bidding arrives in FEAT-007, so until then the
 * history of an existing listing is empty rather than missing.
 */
@Service
public class GetBidHistory {

    private static final int MAX_SIZE = 100;

    private final CatalogRepository repository;
    private final BidHistoryPort history;

    public GetBidHistory(CatalogRepository repository, BidHistoryPort history) {
        this.repository = repository;
        this.history = history;
    }

    public Result<CatalogPage<BidView>> handle(UUID id, int page, int size) {
        if (repository.findVisibleById(id).isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 20), MAX_SIZE);
        long total = history.count(id);
        List<BidView> items = history.history(id, (safePage - 1) * safeSize, safeSize);
        return Result.ok(CatalogPage.of(items, safePage, safeSize, total));
    }
}
