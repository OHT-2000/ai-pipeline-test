package com.marketplace.catalog.application;

import com.marketplace.catalog.domain.BidView;
import java.util.List;
import java.util.UUID;

/** Public bid history, masked (RULE-602). Implemented by the trading module. */
public interface BidHistoryPort {

    List<BidView> history(UUID listingId, int offset, int limit);

    long count(UUID listingId);
}
