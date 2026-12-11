package com.marketplace.trading.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.platform.money.Money;
import com.marketplace.trading.application.BidAccepted;
import com.marketplace.trading.application.BidRateLimiter;
import com.marketplace.trading.application.BuyNow;
import com.marketplace.trading.application.PlaceBid;
import com.marketplace.trading.application.SaleCompleted;
import com.marketplace.trading.infrastructure.IdempotencyStore;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-701…FR-704 and FR-709: bidding and buy-now, both guarded by an idempotency key. */
@RestController
@RequestMapping("/api/v1/listings/{id}")
public class TradingController {

    public record BidRequest(Money amount) {
    }

    public record BidResponse(BidAccepted bid, Money currentHighBid, int bidCount, Money minimumNextBid) {
    }

    private final PlaceBid placeBid;
    private final BuyNow buyNow;
    private final BidRateLimiter rateLimiter;
    private final IdempotencyStore idempotency;
    private final ResultResponses responses;
    private final ObjectMapper json;

    public TradingController(PlaceBid placeBid, BuyNow buyNow, BidRateLimiter rateLimiter,
                             IdempotencyStore idempotency, ResultResponses responses, ObjectMapper json) {
        this.placeBid = placeBid;
        this.buyNow = buyNow;
        this.rateLimiter = rateLimiter;
        this.idempotency = idempotency;
        this.responses = responses;
        this.json = json;
    }

    @PostMapping("/bids")
    public ResponseEntity<Object> bid(@PathVariable UUID id, @RequestBody BidRequest body,
                                      @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                      HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        String endpoint = "POST /listings/" + id + "/bids";
        String payload = id + "|" + (body.amount() == null ? "" : body.amount().amountMinor()) + "|"
                + (body.amount() == null ? "" : body.amount().currency());
        Optional<ResponseEntity<Object>> replay = replay(caller, endpoint, key, payload, request);
        if (replay.isPresent()) {
            return replay.get();
        }
        if (!rateLimiter.tryAcquire(caller.id())) {
            return ResponseEntity.status(429)
                    .header("Retry-After", String.valueOf(rateLimiter.retryAfterSeconds()))
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problemBody(DomainError.of(ErrorCodes.RATE_LIMITED,
                            "Too many bids. Try again shortly"), request));
        }
        if (body.amount() == null) {
            return problem(DomainError.validation("The amount is required", java.util.List.of()), request);
        }
        Result<BidAccepted> result = placeBid.handle(id, caller, body.amount().amountMinor(),
                body.amount().currency());
        if (!result.isOk()) {
            return responses.toResponse(result, value -> ResponseEntity.ok(value), request);
        }
        BidAccepted accepted = ((Result.Ok<BidAccepted>) result).value();
        BidResponse response = new BidResponse(accepted, accepted.currentHighBid(), accepted.bidCount(),
                accepted.minimumNextBid());
        store(caller, endpoint, key, payload, 201, response);
        return ResponseEntity.status(201).contentType(MediaType.APPLICATION_JSON).body(response);
    }

    @PostMapping("/buy-now")
    public ResponseEntity<Object> buyNow(@PathVariable UUID id,
                                         @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                         HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        String endpoint = "POST /listings/" + id + "/buy-now";
        Optional<ResponseEntity<Object>> replay = replay(caller, endpoint, key, id.toString(), request);
        if (replay.isPresent()) {
            return replay.get();
        }
        Result<SaleCompleted> result = buyNow.handle(id, caller);
        if (!result.isOk()) {
            return responses.toResponse(result, value -> ResponseEntity.ok(value), request);
        }
        SaleCompleted sale = ((Result.Ok<SaleCompleted>) result).value();
        store(caller, endpoint, key, id.toString(), 201, sale);
        return ResponseEntity.status(201).contentType(MediaType.APPLICATION_JSON).body(sale);
    }

    /** Returns the stored response for a replayed key, or rejects a key reused with another body. */
    private Optional<ResponseEntity<Object>> replay(AuthenticatedUser caller, String endpoint, String key,
                                                    String payload, HttpServletRequest request) {
        if (key == null || key.isBlank()) {
            return Optional.of(problem(DomainError.of(ErrorCodes.IDEMPOTENCY_KEY_REQUIRED,
                    "This request requires an Idempotency-Key header"), request));
        }
        Optional<IdempotencyStore.Stored> stored = idempotency.find(caller.id(), key);
        if (stored.isEmpty()) {
            return Optional.empty();
        }
        IdempotencyStore.Stored previous = stored.get();
        if (!previous.endpoint().equals(endpoint)
                || !previous.requestHash().equals(IdempotencyStore.hash(payload))) {
            return Optional.of(problem(DomainError.of(ErrorCodes.IDEMPOTENCY_CONFLICT,
                    "This Idempotency-Key was used with a different request"), request));
        }
        return Optional.of(ResponseEntity.status(previous.status())
                .contentType(MediaType.APPLICATION_JSON).body(previous.body()));
    }

    private void store(AuthenticatedUser caller, String endpoint, String key, String payload, int status,
                       Object body) {
        try {
            idempotency.save(caller.id(), endpoint, key, IdempotencyStore.hash(payload), status,
                    json.writeValueAsString(body));
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private ResponseEntity<Object> problem(DomainError error, HttpServletRequest request) {
        return responses.toResponse(Result.err(error), value -> ResponseEntity.ok(value), request);
    }

    private Object problemBody(DomainError error, HttpServletRequest request) {
        return problem(error, request).getBody();
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
