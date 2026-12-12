package com.marketplace.privacy.api;

import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.privacy.application.PrivacyService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-1303…FR-1305 and RULE-1305: self-service only, and only over the caller's own data. */
@RestController
@RequestMapping("/api/v1/me/privacy")
public class PrivacyController {

    private final PrivacyService privacy;
    private final ResultResponses responses;

    public PrivacyController(PrivacyService privacy, ResultResponses responses) {
        this.privacy = privacy;
        this.responses = responses;
    }

    @PostMapping("/exports")
    public ResponseEntity<Object> requestExport(HttpServletRequest request) {
        return responses.toResponse(privacy.requestExport(caller(request).id()),
                body -> ResponseEntity.status(202).body(body), request);
    }

    @GetMapping("/requests")
    public ResponseEntity<Object> requests(HttpServletRequest request) {
        return ResponseEntity.ok(privacy.requests(caller(request).id()));
    }

    @GetMapping("/exports/{requestId}/download")
    public ResponseEntity<Object> download(@PathVariable UUID requestId, HttpServletRequest request) {
        return responses.toResponse(privacy.download(caller(request).id(), requestId),
                archive -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"export.zip\"")
                        .contentType(MediaType.parseMediaType("application/zip"))
                        .body((Object) archive),
                request);
    }

    @PostMapping("/erasure")
    public ResponseEntity<Object> requestErasure(HttpServletRequest request) {
        return responses.toResponse(privacy.requestErasure(caller(request).id()),
                body -> ResponseEntity.status(202).body(body), request);
    }

    @PostMapping("/erasure/cancel")
    public ResponseEntity<Object> cancelErasure(HttpServletRequest request) {
        return responses.toResponse(privacy.cancelErasure(caller(request).id()),
                body -> ResponseEntity.ok(body), request);
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
