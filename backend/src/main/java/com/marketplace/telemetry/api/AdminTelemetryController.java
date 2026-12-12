package com.marketplace.telemetry.api;

import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.identity.domain.Role;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.telemetry.application.TelemetryService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-1201 and FR-1204: aggregates and the audit trail, for an admin only. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminTelemetryController {

    private final TelemetryService telemetry;
    private final ResultResponses responses;

    public AdminTelemetryController(TelemetryService telemetry, ResultResponses responses) {
        this.telemetry = telemetry;
        this.responses = responses;
    }

    @GetMapping("/metrics")
    public ResponseEntity<Object> metrics(@RequestParam(required = false) LocalDate from,
                                          @RequestParam(required = false) LocalDate to,
                                          HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        if (from != null && to != null && from.isAfter(to)) {
            return responses.toResponse(Result.err(DomainError.validation("from must not be after to",
                    java.util.List.of(new com.marketplace.platform.error.FieldViolation("from", "after to")))),
                    value -> ResponseEntity.ok(value), request);
        }
        return ResponseEntity.ok(telemetry.metrics(from, to));
    }

    @GetMapping("/audit")
    public ResponseEntity<Object> audit(@RequestParam(required = false) String targetType,
                                        @RequestParam(required = false) UUID targetId,
                                        @RequestParam(required = false) UUID actorId,
                                        @RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        if (!allowed(caller, request)) {
            return guard(caller, request);
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ResponseEntity.ok(Map.of(
                "items", telemetry.audit(targetType, targetId, actorId, (safePage - 1) * safeSize, safeSize),
                "page", safePage, "size", safeSize,
                "totalItems", telemetry.countAudit(targetType, targetId, actorId)));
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
