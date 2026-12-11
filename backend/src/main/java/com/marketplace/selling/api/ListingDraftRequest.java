package com.marketplace.selling.api;

import com.marketplace.platform.money.Money;
import com.marketplace.selling.domain.AuctionTerms;
import com.marketplace.selling.domain.Condition;
import com.marketplace.selling.domain.ListingDraft;
import com.marketplace.selling.domain.SaleMode;
import java.util.UUID;

public record ListingDraftRequest(String title, String description, UUID categoryId, String condition,
                                  String saleMode, Money price, AuctionTerms auction, Integer version) {

    public ListingDraft toDraft() {
        return new ListingDraft(title, description, categoryId,
                condition == null ? null : Condition.valueOf(condition.trim().toUpperCase(java.util.Locale.ROOT)),
                saleMode == null ? null : SaleMode.valueOf(saleMode.trim().toUpperCase(java.util.Locale.ROOT)),
                price, auction);
    }
}
