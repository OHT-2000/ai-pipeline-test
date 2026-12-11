package com.marketplace.trading.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.trading.application.CancelOrder;
import com.marketplace.trading.application.ConfirmReceipt;
import com.marketplace.trading.application.CreateOrder;
import com.marketplace.trading.application.OrderRepository;
import com.marketplace.trading.application.OrderView;
import com.marketplace.trading.application.PayOrder;
import com.marketplace.trading.domain.Order;
import com.marketplace.trading.infrastructure.IdempotencyStore;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-801…FR-809: the order lifecycle, its lists and the contact gate. */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    public record CreateOrderRequest(UUID listingId) {
    }

    private final CreateOrder createOrder;
    private final PayOrder payOrder;
    private final CancelOrder cancelOrder;
    private final ConfirmReceipt confirmReceipt;
    private final OrderRepository orders;
    private final IdempotencyStore idempotency;
    private final ResultResponses responses;
    private final ObjectMapper json;

    public OrderController(CreateOrder createOrder, PayOrder payOrder, CancelOrder cancelOrder,
                           ConfirmReceipt confirmReceipt, OrderRepository orders, IdempotencyStore idempotency,
                           ResultResponses responses, ObjectMapper json) {
        this.createOrder = createOrder;
        this.payOrder = payOrder;
        this.cancelOrder = cancelOrder;
        this.confirmReceipt = confirmReceipt;
        this.orders = orders;
        this.idempotency = idempotency;
        this.responses = responses;
        this.json = json;
    }

    @PostMapping
    public ResponseEntity<Object> create(@RequestBody CreateOrderRequest body,
                                         @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                         HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        String endpoint = "POST /orders";
        if (body == null || body.listingId() == null) {
            return problem(DomainError.validation("The listingId is required", List.of()), request);
        }
        Optional<ResponseEntity<Object>> replay = replay(caller, endpoint, key, body.listingId().toString(), request);
        if (replay.isPresent()) {
            return replay.get();
        }
        Result<OrderView> result = createOrder.handle(body.listingId(), caller);
        return store(caller, endpoint, key, body.listingId().toString(), result, request, 201);
    }

    @GetMapping
    public ResponseEntity<Object> list(@RequestParam(defaultValue = "buyer") String role,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        boolean asSeller = "seller".equalsIgnoreCase(role);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<Order> found = orders.listFor(caller.id(), asSeller, status, (safePage - 1) * safeSize, safeSize);
        long total = orders.countFor(caller.id(), asSeller, status);
        List<OrderView> items = found.stream()
                .map(order -> OrderView.from(order, caller.id(), contactFor(order, caller.id())))
                .toList();
        return ResponseEntity.ok(Map.of("items", items, "page", safePage, "size", safeSize,
                "totalItems", total));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> detail(@PathVariable UUID id, HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        Optional<Order> found = orders.findById(id);
        if (found.isEmpty() || !found.get().belongsTo(caller.id())) {
            return problem(DomainError.of(ErrorCodes.NOT_FOUND, "The order does not exist"), request);
        }
        Order order = found.get();
        return ResponseEntity.ok(OrderView.from(order, caller.id(), contactFor(order, caller.id())));
    }

    @PostMapping("/{id}/payment")
    public ResponseEntity<Object> pay(@PathVariable UUID id,
                                      @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                      HttpServletRequest request) {
        AuthenticatedUser caller = caller(request);
        String endpoint = "POST /orders/" + id + "/payment";
        Optional<ResponseEntity<Object>> replay = replay(caller, endpoint, key, id.toString(), request);
        if (replay.isPresent()) {
            return replay.get();
        }
        return store(caller, endpoint, key, id.toString(), payOrder.handle(id, caller), request, 200);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<Object> cancel(@PathVariable UUID id, HttpServletRequest request) {
        return responses.toResponse(cancelOrder.handle(id, caller(request)),
                value -> ResponseEntity.ok(value), request);
    }

    @PostMapping("/{id}/confirm-receipt")
    public ResponseEntity<Object> confirm(@PathVariable UUID id, HttpServletRequest request) {
        return responses.toResponse(confirmReceipt.handle(id, caller(request)),
                value -> ResponseEntity.ok(value), request);
    }

    private com.marketplace.trading.application.ContactDetails contactFor(Order order, UUID viewerId) {
        if (!order.status().paidOrLater()) {
            return null;
        }
        UUID counterparty = order.buyerId().equals(viewerId) ? order.sellerId()
                : order.sellerId().equals(viewerId) ? order.buyerId() : null;
        return counterparty == null ? null : orders.contactOf(counterparty).orElse(null);
    }

    private ResponseEntity<Object> store(AuthenticatedUser caller, String endpoint, String key, String payload,
                                         Result<OrderView> result, HttpServletRequest request, int status) {
        if (!result.isOk()) {
            return responses.toResponse(result, value -> ResponseEntity.ok(value), request);
        }
        OrderView view = ((Result.Ok<OrderView>) result).value();
        try {
            idempotency.save(caller.id(), endpoint, key, IdempotencyStore.hash(payload), status,
                    json.writeValueAsString(view));
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException(impossible);
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(view);
    }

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

    private ResponseEntity<Object> problem(DomainError error, HttpServletRequest request) {
        return responses.toResponse(Result.err(error), value -> ResponseEntity.ok(value), request);
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
