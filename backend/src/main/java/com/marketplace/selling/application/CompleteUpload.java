package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.ImageInfo;
import com.marketplace.selling.domain.ImageInspector;
import com.marketplace.selling.domain.ListingRules;
import com.marketplace.selling.domain.MediaUpload;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * FR-504/RULE-510: the uploaded bytes are inspected before the media becomes usable, and a rejected
 * object is deleted from storage so nothing orphaned is retained (AC-047).
 */
@Service
public class CompleteUpload {

    private static final Duration PREVIEW_TTL = Duration.ofMinutes(10);

    private final MediaRepository media;
    private final ObjectStorage storage;
    private final Clock clock;

    public CompleteUpload(MediaRepository media, ObjectStorage storage, Clock clock) {
        this.media = media;
        this.storage = storage;
        this.clock = clock;
    }

    public Result<MediaView> handle(AuthenticatedUser actor, UUID mediaId) {
        Optional<MediaUpload> found = media.findById(mediaId);
        if (found.isEmpty() || !found.get().isOwnedBy(actor.id())) {
            return Result.err(DomainError.of(ErrorCodes.MEDIA_NOT_FOUND, "The upload does not exist"));
        }
        MediaUpload upload = found.get();
        Optional<byte[]> bytes = storage.read(upload.objectKey());
        if (bytes.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.UNSUPPORTED_IMAGE,
                    "No file was uploaded for this intent"));
        }
        if (bytes.get().length > ListingRules.MAX_IMAGE_BYTES) {
            reject(upload);
            return Result.err(DomainError.of(ErrorCodes.IMAGE_TOO_LARGE, "Images may not exceed 5 MiB"));
        }
        Optional<ImageInfo> info = ImageInspector.inspect(bytes.get());
        if (info.isEmpty() || !info.get().contentType().equals(upload.contentType())) {
            reject(upload);
            return Result.err(DomainError.of(ErrorCodes.UNSUPPORTED_IMAGE,
                    "Only JPEG and PNG images are accepted"));
        }
        media.markReady(mediaId, info.get().byteSize(), info.get().width(), info.get().height(), clock.instant());
        return Result.ok(new MediaView(mediaId, "READY", info.get().contentType(), info.get().byteSize(),
                info.get().width(), info.get().height(), storage.presignGet(upload.objectKey(), PREVIEW_TTL)));
    }

    private void reject(MediaUpload upload) {
        storage.delete(upload.objectKey());
        media.markRejected(upload.id());
    }
}
