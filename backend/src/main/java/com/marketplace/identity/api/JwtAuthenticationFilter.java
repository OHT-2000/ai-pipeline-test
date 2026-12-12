package com.marketplace.identity.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.identity.application.AccessTokenParser;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Verifies the bearer token and gates every API path that is not explicitly public. The server is the
 * enforcement point (FR-203).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String PRINCIPAL_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".principal";

    /** Paths that require a bearer token. Unknown paths fall through so they return 404, not 401 (AC-002). */
    private static final List<String> PROTECTED_PREFIXES = List.of("/api/v1/me", "/api/v1/admin", "/api/v1/listings", "/api/v1/media");

    private final AccessTokenParser tokenParser;
    private final ProblemDetailsFactory problemDetails;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    public JwtAuthenticationFilter(AccessTokenParser tokenParser, ProblemDetailsFactory problemDetails,
                                   ObjectMapper objectMapper, JdbcTemplate jdbc) {
        this.tokenParser = tokenParser;
        this.problemDetails = problemDetails;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            chain.doFilter(request, response);
            return;
        }

        String token = bearerToken(request);
        if (token != null) {
            Optional<AuthenticatedUser> principal = tokenParser.parse(token);
            if (principal.isEmpty()) {
                unauthorized(request, response);
                return;
            }
            String accountStatus = jdbc.queryForList("select status from app_user where id = ?",
                    String.class, principal.get().id()).stream().findFirst().orElse("ACTIVE");
            boolean mayCancelErasure = path.endsWith("/privacy/erasure/cancel");
            if (!"ACTIVE".equals(accountStatus) && !mayCancelErasure) {
                blocked(request, response, accountStatus);
                return;
            }
            request.setAttribute(PRINCIPAL_ATTRIBUTE, principal.get());
        }

        if (isProtected(path) && request.getAttribute(PRINCIPAL_ATTRIBUTE) == null) {
            unauthorized(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isProtected(String path) {
        return PROTECTED_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        String token = header.substring("Bearer ".length()).trim();
        return token.isEmpty() ? null : token;
    }

    /** AC-142: a pending deletion is reported as such, not as a suspension. */
    private void blocked(HttpServletRequest request, HttpServletResponse response, String accountStatus)
            throws IOException {
        DomainError error = "PENDING_DELETION".equals(accountStatus)
                ? DomainError.of(ErrorCodes.ACCOUNT_PENDING_DELETION, "This account is pending deletion")
                : DomainError.of(ErrorCodes.ACCOUNT_SUSPENDED, "This account is suspended");
        response.setStatus(error.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                problemDetails.from(error, CorrelationIdFilter.of(request)));
    }

    private void unauthorized(HttpServletRequest request, HttpServletResponse response) throws IOException {
        DomainError error = DomainError.of(ErrorCodes.UNAUTHENTICATED, "A valid access token is required");
        response.setStatus(error.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                problemDetails.from(error, CorrelationIdFilter.of(request)));
    }
}
