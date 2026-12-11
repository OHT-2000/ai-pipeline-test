package com.marketplace.platform.error;

import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.function.Function;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Turns a {@link Result} into an HTTP response so controllers never build error bodies themselves
 * (RULE-104). Success mapping stays with the controller.
 */
@Component
public class ResultResponses {

    private final ProblemDetailsFactory problemDetailsFactory;

    public ResultResponses(ProblemDetailsFactory problemDetailsFactory) {
        this.problemDetailsFactory = problemDetailsFactory;
    }

    public <T> ResponseEntity<Object> toResponse(Result<T> result,
                                                 Function<T, ResponseEntity<Object>> onSuccess,
                                                 HttpServletRequest request) {
        return switch (result) {
            case Result.Ok<T> ok -> onSuccess.apply(ok.value());
            case Result.Err<T> err -> {
                DomainError error = err.error();
                yield ResponseEntity.status(error.status())
                        .body(problemDetailsFactory.from(error, CorrelationIdFilter.of(request)));
            }
        };
    }
}
