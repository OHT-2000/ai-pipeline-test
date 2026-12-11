package com.marketplace.selling.api;

import java.util.List;

public record ListingPage(List<ListingManageView> items, int page, int size, long totalItems) {
}
