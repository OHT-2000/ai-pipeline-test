package com.marketplace.banner.api;

import com.marketplace.banner.application.BannerService;
import com.marketplace.banner.application.CategoryAdminService;
import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.identity.domain.Role;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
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

/** FR-1104: banners and categories are administered by an admin and nobody else. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminBannerController {

    public record BannerRequest(String title, UUID mediaId, String imageUrl, String altText, String targetUrl,
                                String slot, Instant startsAt, Instant endsAt, Boolean active, Integer version) {
    }

    public record CategoryRequest(String slug, String name, Integer sortOrder, Boolean active) {
    }

    private final BannerService banners;
    private final CategoryAdminService categories;
    private final ResultResponses responses;

    public AdminBannerController(BannerService banners, CategoryAdminService categories,
                                 ResultResponses responses) {
        this.banners = banners;
        this.categories = categories;
        this.responses = responses;
    }

    @GetMapping("/banners")
    public ResponseEntity<Object> list(@RequestParam(required = false) Boolean active,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ResponseEntity.ok(Map.of("items", banners.listAdmin(active, (safePage - 1) * safeSize, safeSize),
                "page", safePage, "size", safeSize, "totalItems", banners.countAdmin(active)));
    }

    @PostMapping("/banners")
    public ResponseEntity<Object> create(@RequestBody BannerRequest body, HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(banners.create(toServiceRequest(body), caller.id()),
                value -> ResponseEntity.status(201).body(value), request);
    }

    @PutMapping("/banners/{id}")
    public ResponseEntity<Object> update(@PathVariable UUID id, @RequestBody BannerRequest body,
                                         HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(banners.update(id, toServiceRequest(body),
                body == null ? null : body.version()), value -> ResponseEntity.ok(value), request);
    }

    @DeleteMapping("/banners/{id}")
    public ResponseEntity<Object> delete(@PathVariable UUID id, HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(banners.delete(id), value -> ResponseEntity.noContent().build(), request);
    }

    @GetMapping("/banners/{id}/stats")
    public ResponseEntity<Object> stats(@PathVariable UUID id,
                                        @RequestParam(required = false) LocalDate from,
                                        @RequestParam(required = false) LocalDate to,
                                        HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(banners.stats(id, from, to), value -> ResponseEntity.ok(value), request);
    }

    @GetMapping("/categories")
    public ResponseEntity<Object> listCategories(HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return ResponseEntity.ok(categories.list());
    }

    @PostMapping("/categories")
    public ResponseEntity<Object> createCategory(@RequestBody CategoryRequest body, HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(categories.create(body == null ? null : body.slug(),
                        body == null ? null : body.name(), body == null ? null : body.sortOrder()),
                value -> ResponseEntity.status(201).body(value), request);
    }

    @PutMapping("/categories/{id}")
    public ResponseEntity<Object> updateCategory(@PathVariable UUID id, @RequestBody CategoryRequest body,
                                                 HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(categories.update(id, body == null ? null : body.name(),
                        body == null ? null : body.sortOrder(), body == null ? null : body.active()),
                value -> ResponseEntity.ok(value), request);
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Object> deleteCategory(@PathVariable UUID id, HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        return responses.toResponse(categories.delete(id), value -> ResponseEntity.noContent().build(), request);
    }

    private static BannerService.Request toServiceRequest(BannerRequest body) {
        return body == null ? null : new BannerService.Request(body.title(), body.mediaId(), body.imageUrl(),
                body.altText(), body.targetUrl(), body.slot(), body.startsAt(), body.endsAt(), body.active());
    }

    private static boolean allowed(AuthenticatedUser caller, HttpServletRequest request) {
        return caller != null && caller.hasRole(Role.ADMIN);
    }

    private ResponseEntity<Object> guard(AuthenticatedUser caller, HttpServletRequest request) {
        DomainError error = caller == null
                ? DomainError.of(ErrorCodes.UNAUTHENTICATED, "A valid access token is required")
                : DomainError.of(ErrorCodes.FORBIDDEN, "Admin role required");
        return responses.toResponse(Result.err(error), value -> ResponseEntity.ok(value), request);
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
