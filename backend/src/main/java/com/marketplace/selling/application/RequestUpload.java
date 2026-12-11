package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.ListingRules;
import com.marketplace.selling.domain.MediaUpload;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** FR-504: the server owns the object key and only signs a short-lived PUT. */
@Service
public class RequestUpload {

    private static final Duration UPLOAD_TTL = Duration.ofMinutes(10);

    private final MediaRepository media;
    private final ObjectStorage storage;
    private final Clock clock;

    public RequestUpload(MediaRepository media, ObjectStorage storage, Clock clock) {
        this.media = media;
        this.storage = storage;
        this.clock = clock;
    }

    public Result<UploadIntent> handle(AuthenticatedUser actor, String fileName, String contentType, long byteSize) {
        Optional<DomainError> invalid = ListingRules.validateImageUpload(contentType, byteSize);
        if (invalid.isPresent()) {
            return Result.err(invalid.get());
        }
        Instant now = clock.instant();
        String key = "listings/" + actor.id() + "/" + UUID.randomUUID() + extension(contentType);
        MediaUpload upload = media.insertPending(actor.id(), key, contentType, byteSize, now);
        String url = storage.presignPut(key, contentType, UPLOAD_TTL);
        return Result.ok(new UploadIntent(upload.id(), key, url, now.plus(UPLOAD_TTL)));
    }

    private static String extension(String contentType) {
        return "image/png".equals(contentType.toLowerCase(Locale.ROOT)) ? ".png" : ".jpg";
    }
}
