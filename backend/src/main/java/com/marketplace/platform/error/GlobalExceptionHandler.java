package com.marketplace.platform.error;

import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * The only place that renders error responses (RULE-101, RULE-104). Business rejections arrive as
 * {@link DomainError} values; exceptions here are framework or infrastructure faults.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ProblemDetailsFactory problemDetailsFactory;

    public GlobalExceptionHandler(ProblemDetailsFactory problemDetailsFactory) {
        this.problemDetailsFactory = problemDetailsFactory;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleInvalidBody(MethodArgumentNotValidException exception,
                                                    HttpServletRequest request) {
        List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
                .toList();
        return render(DomainError.validation("The request body is invalid", violations), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException exception,
                                                     HttpServletRequest request) {
        Class<?> requiredType = exception.getRequiredType();
        String expected = requiredType == null ? "the expected type" : requiredType.getSimpleName();
        DomainError error = DomainError.validation("A request parameter has the wrong type",
                List.of(new FieldViolation(exception.getName(), "must be " + expected)));
        return render(error, request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ProblemDetail> handleMissingParameter(MissingServletRequestParameterException exception,
                                                         HttpServletRequest request) {
        DomainError error = DomainError.validation("A required request parameter is missing",
                List.of(new FieldViolation(exception.getParameterName(), "is required")));
        return render(error, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> handleUnreadableBody(HttpMessageNotReadableException exception,
                                                       HttpServletRequest request) {
        DomainError error = DomainError.validation("The request body could not be parsed",
                List.of(new FieldViolation("body", "is malformed")));
        return render(error, request);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    ResponseEntity<ProblemDetail> handleNotFound(Exception exception, HttpServletRequest request) {
        return render(DomainError.of(ErrorCodes.NOT_FOUND, "No resource exists at this path"), request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> handleMethodNotAllowed(HttpRequestMethodNotSupportedException exception,
                                                         HttpServletRequest request) {
        return render(DomainError.of(ErrorCodes.METHOD_NOT_ALLOWED,
                "The HTTP method is not supported for this path"), request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ProblemDetail> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException exception,
                                                             HttpServletRequest request) {
        DomainError error = DomainError.validation("The content type is not supported",
                List.of(new FieldViolation("Content-Type", "must be application/json")));
        return render(error, request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ProblemDetail> handlePayloadTooLarge(MaxUploadSizeExceededException exception,
                                                        HttpServletRequest request) {
        return render(DomainError.of(ErrorCodes.PAYLOAD_TOO_LARGE,
                "The request body exceeds the allowed size"), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception, HttpServletRequest request) {
        String correlationId = CorrelationIdFilter.of(request);
        LOG.error("Unhandled exception [correlationId={}]", correlationId, exception);
        return render(DomainError.of(ErrorCodes.INTERNAL_ERROR, "An unexpected error occurred"), request);
    }

    private ResponseEntity<ProblemDetail> render(DomainError error, HttpServletRequest request) {
        ProblemDetail problem = problemDetailsFactory.from(error, CorrelationIdFilter.of(request));
        HttpStatus status = error.status();
        return ResponseEntity.status(status).body(problem);
    }
}
