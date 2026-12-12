package com.marketplace.inquiry.api;

import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.inquiry.application.CloseThread;
import com.marketplace.inquiry.application.InquiryRepository;
import com.marketplace.inquiry.application.InquiryView;
import com.marketplace.inquiry.application.OpenInquiry;
import com.marketplace.inquiry.application.SendMessage;
import com.marketplace.inquiry.domain.InquiryThread;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-901…FR-906: private threads that never carry an address (AC-105). */
@RestController
@RequestMapping("/api/v1/inquiries")
public class InquiryController {

    public record OpenRequest(UUID listingId) {
    }

    public record MessageRequest(String body) {
    }

    private final OpenInquiry openInquiry;
    private final SendMessage sendMessage;
    private final CloseThread closeThread;
    private final InquiryRepository threads;
    private final ResultResponses responses;

    public InquiryController(OpenInquiry openInquiry, SendMessage sendMessage, CloseThread closeThread,
                             InquiryRepository threads, ResultResponses responses) {
        this.openInquiry = openInquiry;
        this.sendMessage = sendMessage;
        this.closeThread = closeThread;
        this.threads = threads;
        this.responses = responses;
    }

    @PostMapping
    public ResponseEntity<Object> open(@RequestBody OpenRequest body, HttpServletRequest request) {
        if (body == null || body.listingId() == null) {
            return problem(DomainError.validation("The listingId is required", List.of()), request);
        }
        return responses.toResponse(openInquiry.handle(body.listingId(), caller(request)),
                value -> ResponseEntity.ok(InquiryView.from(value)), request);
    }

    @GetMapping
    public ResponseEntity<Object> list(@RequestParam(defaultValue = "buyer") String role,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        boolean asSeller = "seller".equalsIgnoreCase(role);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<InquiryView> items = threads.listFor(caller.id(), asSeller, (safePage - 1) * safeSize, safeSize)
                .stream().map(InquiryView::from).toList();
        return ResponseEntity.ok(Map.of("items", items, "page", safePage, "size", safeSize,
                "totalItems", threads.countFor(caller.id(), asSeller)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> detail(@PathVariable UUID id, HttpServletRequest request) {
        return participantThread(id, request).<ResponseEntity<Object>>map(thread -> ResponseEntity.ok(InquiryView.from(thread)))
                .orElseGet(() -> problem(DomainError.of(ErrorCodes.NOT_FOUND, "The thread does not exist"),
                        request));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<Object> send(@PathVariable UUID id, @RequestBody MessageRequest body,
                                       HttpServletRequest request) {
        Result<?> result = sendMessage.handle(id, caller(request), body == null ? null : body.body());
        return responses.toResponse(result, value -> ResponseEntity.status(201).body(value), request);
    }

    @PostMapping("/{id}/close")
    public ResponseEntity<Object> close(@PathVariable UUID id, HttpServletRequest request) {
        return responses.toResponse(closeThread.handle(id, caller(request)),
                value -> ResponseEntity.ok(InquiryView.from(value)), request);
    }

    private Optional<InquiryThread> participantThread(UUID id, HttpServletRequest request) {
        return threads.findById(id).filter(thread -> thread.involves(caller(request).id()));
    }

    private ResponseEntity<Object> problem(DomainError error, HttpServletRequest request) {
        return responses.toResponse(Result.err(error), value -> ResponseEntity.ok(value), request);
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
