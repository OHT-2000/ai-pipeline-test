package com.marketplace.selling.api;

import com.marketplace.access.application.PageResult;
import com.marketplace.identity.api.CurrentUser;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.selling.application.ArchiveListing;
import com.marketplace.selling.application.AttachImage;
import com.marketplace.selling.application.CreateDraft;
import com.marketplace.selling.application.DeleteDraft;
import com.marketplace.selling.application.GetManagedListing;
import com.marketplace.selling.application.ListMyListings;
import com.marketplace.selling.application.ListingView;
import com.marketplace.selling.application.ListingViews;
import com.marketplace.selling.application.PublishListing;
import com.marketplace.selling.application.RemoveImage;
import com.marketplace.selling.application.UpdateListing;
import com.marketplace.selling.domain.Listing;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/listings")
public class ListingController {

    private final CreateDraft createDraft;
    private final UpdateListing updateListing;
    private final PublishListing publishListing;
    private final ArchiveListing archiveListing;
    private final DeleteDraft deleteDraft;
    private final GetManagedListing getManagedListing;
    private final ListMyListings listMyListings;
    private final AttachImage attachImage;
    private final RemoveImage removeImage;
    private final ListingViews views;
    private final ResultResponses responses;

    public ListingController(CreateDraft createDraft, UpdateListing updateListing, PublishListing publishListing,
                             ArchiveListing archiveListing, DeleteDraft deleteDraft,
                             GetManagedListing getManagedListing, ListMyListings listMyListings,
                             AttachImage attachImage, RemoveImage removeImage, ListingViews views,
                             ResultResponses responses) {
        this.createDraft = createDraft;
        this.updateListing = updateListing;
        this.publishListing = publishListing;
        this.archiveListing = archiveListing;
        this.deleteDraft = deleteDraft;
        this.getManagedListing = getManagedListing;
        this.listMyListings = listMyListings;
        this.attachImage = attachImage;
        this.removeImage = removeImage;
        this.views = views;
        this.responses = responses;
    }

    @PostMapping
    public ResponseEntity<Object> create(@CurrentUser AuthenticatedUser actor,
                                         @RequestBody ListingDraftRequest body, HttpServletRequest request) {
        Result<Listing> result = createDraft.handle(actor, body.toDraft());
        return responses.toResponse(result, listing -> ResponseEntity.status(HttpStatus.CREATED)
                .body(manage(listing)), request);
    }

    @GetMapping("/mine")
    public ResponseEntity<Object> mine(@CurrentUser AuthenticatedUser actor,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       HttpServletRequest request) {
        Result<PageResult<Listing>> result = listMyListings.handle(actor, status, page, size);
        return responses.toResponse(result, resultPage -> ResponseEntity.ok(new ListingPage(
                resultPage.items().stream().map(this::manage).toList(), resultPage.page(), resultPage.size(),
                resultPage.totalItems())), request);
    }

    @GetMapping("/{id}/manage")
    public ResponseEntity<Object> manage(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                         HttpServletRequest request) {
        Result<Listing> result = getManagedListing.handle(actor, id);
        return responses.toResponse(result, listing -> ResponseEntity.ok(manage(listing)), request);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Object> update(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                         @RequestBody ListingDraftRequest body, HttpServletRequest request) {
        int version = body.version() == null ? -1 : body.version();
        Result<Listing> result = updateListing.handle(actor, id, body.toDraft(), version);
        return responses.toResponse(result, listing -> ResponseEntity.ok(manage(listing)), request);
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<Object> publish(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                          @RequestBody VersionRequest body, HttpServletRequest request) {
        Result<Listing> result = publishListing.handle(actor, id, body.version());
        return responses.toResponse(result, listing -> ResponseEntity.ok(manage(listing)), request);
    }

    @PostMapping("/{id}/archive")
    public ResponseEntity<Object> archive(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                          @RequestBody VersionRequest body, HttpServletRequest request) {
        Result<Listing> result = archiveListing.handle(actor, id, body.version());
        return responses.toResponse(result, listing -> ResponseEntity.ok(manage(listing)), request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Object> delete(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                         HttpServletRequest request) {
        Result<Boolean> result = deleteDraft.handle(actor, id);
        return responses.toResponse(result, deleted -> ResponseEntity.noContent().build(), request);
    }

    @PostMapping("/{id}/images")
    public ResponseEntity<Object> attachImage(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                              @RequestBody AttachImageRequest body, HttpServletRequest request) {
        Result<Listing> result = attachImage.handle(actor, id, body.mediaId(), Boolean.TRUE.equals(body.primary()));
        return responses.toResponse(result, listing -> ResponseEntity.ok(manage(listing)), request);
    }

    @DeleteMapping("/{id}/images/{imageId}")
    public ResponseEntity<Object> removeImage(@CurrentUser AuthenticatedUser actor, @PathVariable UUID id,
                                              @PathVariable UUID imageId, HttpServletRequest request) {
        Result<Listing> result = removeImage.handle(actor, id, imageId);
        return responses.toResponse(result, listing -> ResponseEntity.ok(manage(listing)), request);
    }

    private ListingManageView manage(Listing listing) {
        ListingView view = views.assemble(listing);
        return ListingManageView.from(view);
    }
}
