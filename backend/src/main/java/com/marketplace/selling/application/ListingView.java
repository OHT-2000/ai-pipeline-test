package com.marketplace.selling.application;

import com.marketplace.selling.domain.Listing;
import java.util.List;

public record ListingView(Listing listing, Category category, List<ImageView> images) {
}
