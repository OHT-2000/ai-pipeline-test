package com.marketplace.identity.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** RULE-106: fixed-window rate limit on the authentication endpoints. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final boolean enabled;
    private final int limitPerMinute;
    private final ProblemDetailsFactory problemDetails;
    private final ObjectMapper objectMapper;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(@Value("${app.rate-limit.enabled:true}") boolean enabled,
                               @Value("${app.rate-limit.auth-per-minute:10}") int limitPerMinute,
                               ProblemDetailsFactory problemDetails, ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.limitPerMinute = limitPerMinute;
        this.problemDetails = problemDetails;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !request.getRequestURI().startsWith("/api/v1/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis();
        long windowStart = now - WINDOW.toMillis();
        Deque<Long> window = hits.computeIfAbsent(request.getRemoteAddr(), key -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < windowStart) {
                window.pollFirst();
            }
            if (window.size() >= limitPerMinute) {
                DomainError error = DomainError.of(ErrorCodes.RATE_LIMITED, "Too many requests. Try again shortly");
                response.setStatus(error.status().value());
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(WINDOW.toSeconds()));
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(),
                        problemDetails.from(error, CorrelationIdFilter.of(request)));
                return;
            }
            window.addLast(now);
        }
        chain.doFilter(request, response);
    }
}
