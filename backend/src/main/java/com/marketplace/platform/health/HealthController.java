package com.marketplace.platform.health;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Anonymous readiness view: service status, database status and build version (FR-102). */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private static final Logger LOG = LoggerFactory.getLogger(HealthController.class);

    private final DatabaseProbe databaseProbe;
    private final ProblemDetailsFactory problemDetailsFactory;
    private final String version;

    public HealthController(DatabaseProbe databaseProbe, ProblemDetailsFactory problemDetailsFactory,
                            @Value("${app.version:dev}") String version) {
        this.databaseProbe = databaseProbe;
        this.problemDetailsFactory = problemDetailsFactory;
        this.version = version;
    }

    @GetMapping("/health")
    public ResponseEntity<Object> health(@RequestParam(required = false) Boolean verbose,
                                         HttpServletRequest request) {
        boolean databaseUp = probeDatabase();
        if (!databaseUp) {
            ProblemDetail problem = problemDetailsFactory.from(
                    DomainError.of(ErrorCodes.DEPENDENCY_UNAVAILABLE, "The database is not reachable"),
                    CorrelationIdFilter.of(request));
            problem.setProperty("status", "DOWN");
            problem.setProperty("db", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("db", "UP");
        body.put("version", version);
        if (Boolean.TRUE.equals(verbose)) {
            body.put("details", Map.of("database", "reachable"));
        }
        return ResponseEntity.ok(body);
    }

    private boolean probeDatabase() {
        try {
            return databaseProbe.isAvailable();
        } catch (RuntimeException exception) {
            LOG.warn("Database probe failed: {}", exception.getMessage());
            return false;
        }
    }
}
