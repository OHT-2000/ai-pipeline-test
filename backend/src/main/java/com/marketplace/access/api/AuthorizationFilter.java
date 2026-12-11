package com.marketplace.access.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.access.application.RoleResolver;
import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.identity.domain.Role;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Replaces the informational roles from the access token with roles resolved from the database
 * (RULE-401) and enforces the role each protected path requires. Grants therefore take effect without a
 * new login (AC-031).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class AuthorizationFilter extends OncePerRequestFilter {

    private static final Map<String, Role> REQUIRED_ROLES = Map.of("/api/v1/admin", Role.ADMIN);

    private final RoleResolver roleResolver;
    private final ProblemDetailsFactory problemDetails;
    private final ObjectMapper objectMapper;

    public AuthorizationFilter(RoleResolver roleResolver, ProblemDetailsFactory problemDetails,
                               ObjectMapper objectMapper) {
        this.roleResolver = roleResolver;
        this.problemDetails = problemDetails;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Object attribute = request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
        AuthenticatedUser principal = attribute instanceof AuthenticatedUser user ? user : null;

        if (principal != null) {
            Set<Role> effective = roleResolver.effectiveRoles(principal.id());
            principal = new AuthenticatedUser(principal.id(), principal.email(), effective);
            request.setAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE, principal);
        }

        Role required = requiredRole(request.getRequestURI());
        if (required != null && (principal == null || !principal.hasRole(required))) {
            forbidden(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static Role requiredRole(String path) {
        return REQUIRED_ROLES.entrySet().stream()
                .filter(entry -> path.startsWith(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    private void forbidden(HttpServletRequest request, HttpServletResponse response) throws IOException {
        DomainError error = DomainError.of(ErrorCodes.FORBIDDEN, "Your role does not allow this action");
        response.setStatus(error.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                problemDetails.from(error, CorrelationIdFilter.of(request)));
    }
}
