package com.marketplace.selling.api;

import com.marketplace.identity.api.CurrentUser;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.selling.application.CompleteUpload;
import com.marketplace.selling.application.DeleteMedia;
import com.marketplace.selling.application.MediaView;
import com.marketplace.selling.application.RequestUpload;
import com.marketplace.selling.application.UploadIntent;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final RequestUpload requestUpload;
    private final CompleteUpload completeUpload;
    private final DeleteMedia deleteMedia;
    private final ResultResponses responses;

    public MediaController(RequestUpload requestUpload, CompleteUpload completeUpload, DeleteMedia deleteMedia,
                           ResultResponses responses) {
        this.requestUpload = requestUpload;
        this.completeUpload = completeUpload;
        this.deleteMedia = deleteMedia;
        this.responses = responses;
    }

    @PostMapping("/uploads")
    public ResponseEntity<Object> request(@CurrentUser AuthenticatedUser actor,
                                          @RequestBody UploadIntentRequest body, HttpServletRequest request) {
        Result<UploadIntent> result = requestUpload.handle(actor, body.fileName(), body.contentType(),
                body.byteSize());
        return responses.toResponse(result, intent -> ResponseEntity.status(HttpStatus.CREATED).body(intent),
                request);
    }

    @PostMapping("/{mediaId}/complete")
    public ResponseEntity<Object> complete(@CurrentUser AuthenticatedUser actor, @PathVariable UUID mediaId,
                                           HttpServletRequest request) {
        Result<MediaView> result = completeUpload.handle(actor, mediaId);
        return responses.toResponse(result, media -> ResponseEntity.ok(media), request);
    }

    @DeleteMapping("/{mediaId}")
    public ResponseEntity<Object> delete(@CurrentUser AuthenticatedUser actor, @PathVariable UUID mediaId,
                                         HttpServletRequest request) {
        Result<Boolean> result = deleteMedia.handle(actor, mediaId);
        return responses.toResponse(result, deleted -> ResponseEntity.noContent().build(), request);
    }
}
