package com.marketplace.banner.api;

import com.marketplace.banner.application.BannerService;
import com.marketplace.banner.domain.Banner;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-1102: serving and counting are anonymous and store nothing about the visitor. */
@RestController
@RequestMapping("/api/v1/banners")
public class BannerController {

    private final BannerService banners;
    private final ResultResponses responses;

    public BannerController(BannerService banners, ResultResponses responses) {
        this.banners = banners;
        this.responses = responses;
    }

    @GetMapping
    public ResponseEntity<Object> list(@RequestParam(required = false) String slot,
                                       HttpServletRequest request) {
        if (slot != null && Banner.Slot.parse(slot).isEmpty()) {
            return problem(DomainError.validation("Unknown slot", List.of(new FieldViolation("slot", "invalid"))), request);
        }
        return ResponseEntity.ok(banners.serve(slot));
    }

    @PostMapping("/{id}/impression")
    public ResponseEntity<Object> impression(@PathVariable UUID id, HttpServletRequest request) {
        return responses.toResponse(banners.impression(id),
                value -> ResponseEntity.noContent().build(), request);
    }

    @GetMapping("/{id}/click")
    public ResponseEntity<Object> click(@PathVariable UUID id, HttpServletRequest request) {
        return responses.toResponse(banners.click(id),
                target -> ResponseEntity.status(302).location(URI.create(target)).build(), request);
    }

    private ResponseEntity<Object> problem(DomainError error, HttpServletRequest request) {
        return responses.toResponse(Result.err(error), value -> ResponseEntity.ok(value), request);
    }
}
