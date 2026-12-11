package com.marketplace.selling.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.selling.domain.MediaUpload;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class DeleteMedia {

    private final MediaRepository media;
    private final ObjectStorage storage;

    public DeleteMedia(MediaRepository media, ObjectStorage storage) {
        this.media = media;
        this.storage = storage;
    }

    public Result<Boolean> handle(AuthenticatedUser actor, UUID mediaId) {
        Optional<MediaUpload> found = media.findById(mediaId);
        if (found.isEmpty() || !found.get().isOwnedBy(actor.id())) {
            return Result.err(DomainError.of(ErrorCodes.MEDIA_NOT_FOUND, "The media does not exist"));
        }
        if (found.get().isAttached()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "Detach the image before deleting it"));
        }
        storage.delete(found.get().objectKey());
        media.delete(mediaId);
        return Result.ok(Boolean.TRUE);
    }
}
