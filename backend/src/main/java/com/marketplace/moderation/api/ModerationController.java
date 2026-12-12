package com.marketplace.moderation.api;

import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.moderation.application.ModerationRepository;
import com.marketplace.moderation.application.ModerationService;
import com.marketplace.moderation.application.ModerationViews;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-1001…FR-1007: reporting by anyone, decisions by staff only. */
@RestController
@RequestMapping("/api/v1")
public class ModerationController {

    public record ReportRequest(UUID listingId, String reasonCode, String details) {
    }

    public record ResolveRequest(String outcome, String notes) {
    }

    public record HideRequest(String reasonCode, String notes) {
    }

    public record NotesRequest(String notes) {
    }

    private final ModerationService moderation;
    private final ModerationRepository repo;
    private final ResultResponses responses;

    public ModerationController(ModerationService moderation, ModerationRepository repo,
                                ResultResponses responses) {
        this.moderation = moderation;
        this.repo = repo;
        this.responses = responses;
    }

    @PostMapping("/reports")
    public ResponseEntity<Object> report(@RequestBody ReportRequest body, HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (caller == null) {
            return problem(DomainError.of(ErrorCodes.UNAUTHENTICATED, "A valid access token is required"),
                    request);
        }
        if (body == null || body.listingId() == null) {
            return problem(DomainError.validation("The listingId is required", List.of()), request);
        }
        return responses.toResponse(moderation.report(body.listingId(), body.reasonCode(), body.details(), caller),
                value -> ResponseEntity.status(201).body(value), request);
    }

    @GetMapping("/moderation/reports")
    public ResponseEntity<Object> reports(@RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<ModerationViews.ReportView> items = repo.listReports(status, (safePage - 1) * safeSize, safeSize)
                .stream().map(ModerationViews.ReportView::from).toList();
        return ResponseEntity.ok(Map.of("items", items, "page", safePage, "size", safeSize,
                "totalItems", repo.countReports(status)));
    }

    @PostMapping("/moderation/reports/{id}/resolve")
    public ResponseEntity<Object> resolve(@PathVariable UUID id, @RequestBody ResolveRequest body,
                                          HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        return responses.toResponse(moderation.resolve(id, body == null ? null : body.outcome(),
                body == null ? null : body.notes(), caller), value -> ResponseEntity.ok(value), request);
    }

    @PostMapping("/moderation/listings/{id}/hide")
    public ResponseEntity<Object> hide(@PathVariable UUID id, @RequestBody HideRequest body,
                                       HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        return responses.toResponse(moderation.hide(id, body == null ? null : body.reasonCode(),
                body == null ? null : body.notes(), caller), value -> ResponseEntity.ok(value), request);
    }

    @PostMapping("/moderation/listings/{id}/restore")
    public ResponseEntity<Object> restore(@PathVariable UUID id, @RequestBody(required = false) NotesRequest body,
                                          HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        return responses.toResponse(moderation.restore(id, body == null ? null : body.notes(), caller),
                value -> ResponseEntity.ok(value), request);
    }

    @PostMapping("/moderation/users/{id}/suspend")
    public ResponseEntity<Object> suspend(@PathVariable UUID id, @RequestBody HideRequest body,
                                          HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        return responses.toResponse(moderation.suspend(id, body == null ? null : body.reasonCode(),
                body == null ? null : body.notes(), caller), value -> ResponseEntity.ok(value), request);
    }

    @PostMapping("/moderation/users/{id}/unsuspend")
    public ResponseEntity<Object> unsuspend(@PathVariable UUID id,
                                            @RequestBody(required = false) NotesRequest body,
                                            HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        return responses.toResponse(moderation.unsuspend(id, body == null ? null : body.notes(), caller),
                value -> ResponseEntity.ok(value), request);
    }

    @GetMapping("/moderation/actions")
    public ResponseEntity<Object> actions(@RequestParam(required = false) String targetType,
                                          @RequestParam(required = false) UUID targetId,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return forbidden(request);
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<ModerationViews.ActionView> items = repo
                .listActions(targetType, targetId, (safePage - 1) * safeSize, safeSize)
                .stream().map(ModerationViews.ActionView::from).toList();
        return ResponseEntity.ok(Map.of("items", items, "page", safePage, "size", safeSize,
                "totalItems", repo.countActions(targetType, targetId)));
    }

    private boolean allowed(AuthenticatedUser caller, HttpServletRequest request) {
        return caller != null && ModerationService.staff(caller);
    }

    private ResponseEntity<Object> forbidden(HttpServletRequest request) {
        return problem(DomainError.of(ErrorCodes.FORBIDDEN, "Moderator role required"), request);
    }

    private ResponseEntity<Object> problem(DomainError error, HttpServletRequest request) {
        return responses.toResponse(Result.err(error), value -> ResponseEntity.ok(value), request);
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
