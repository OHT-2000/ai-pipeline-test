package com.marketplace.selling.application;

import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingImage;
import com.marketplace.selling.domain.MediaUpload;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Assembles the manage view, minting short-lived preview URLs for each attached image. */
@Service
public class ListingViews {

    private static final Duration PREVIEW_TTL = Duration.ofMinutes(10);

    private final ListingRepository listings;
    private final MediaRepository media;
    private final CategoryRepository categories;
    private final ObjectStorage storage;

    public ListingViews(ListingRepository listings, MediaRepository media, CategoryRepository categories,
                        ObjectStorage storage) {
        this.listings = listings;
        this.media = media;
        this.categories = categories;
        this.storage = storage;
    }

    public ListingView assemble(Listing listing) {
        List<ImageView> images = new ArrayList<>();
        for (ListingImage image : listings.imagesOf(listing.id())) {
            Optional<MediaUpload> upload = media.findById(image.mediaId());
            String previewUrl = upload.map(MediaUpload::objectKey)
                    .map(key -> storage.presignGet(key, PREVIEW_TTL))
                    .orElse(null);
            images.add(new ImageView(image.id(), previewUrl, image.primary(),
                    upload.map(MediaUpload::width).orElse(null), upload.map(MediaUpload::height).orElse(null)));
        }
        return new ListingView(listing, categories.findById(listing.categoryId()).orElse(null), images);
    }
}
