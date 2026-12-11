package com.marketplace.platform.error;

import java.net.URI;
import java.util.Locale;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

/** Single place that turns a {@link DomainError} into an RFC 7807 problem document (RULE-101). */
@Component
public class ProblemDetailsFactory {

    public ProblemDetail from(DomainError error, String instance) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(error.status(), error.message());
        problem.setType(URI.create("https://marketplace.example/problems/" + slug(error.code())));
        problem.setTitle(error.title());
        problem.setInstance(URI.create(instance));
        problem.setProperty("code", error.code());
        problem.setProperty("errors", error.violations());
        if (!error.meta().isEmpty()) {
            problem.setProperty("meta", error.meta());
        }
        return problem;
    }

    static String slug(String code) {
        return code.toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
