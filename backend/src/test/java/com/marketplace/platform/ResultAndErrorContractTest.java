package com.marketplace.platform;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.GlobalExceptionHandler;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag("feature-001")
class ResultAndErrorContractTest {

    private final ProblemDetailsFactory problemDetailsFactory = new ProblemDetailsFactory();
    private final ResultResponses resultResponses = new ResultResponses(problemDetailsFactory);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController(resultResponses))
                .setControllerAdvice(new GlobalExceptionHandler(problemDetailsFactory))
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    @DisplayName("AC-004: Result.Err maps to the declared status and code without throwing")
    void resultErr_mapsToDeclaredStatus() throws Exception {
        mockMvc.perform(get("/api/v1/probe/result-error"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MARKETPLACE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Listing is gone"))
                .andExpect(jsonPath("$.instance").value(not(org.hamcrest.Matchers.emptyString())));
    }

    @Test
    @DisplayName("AC-004: Result.Ok maps to the success response")
    void resultOk_mapsToSuccess() throws Exception {
        mockMvc.perform(get("/api/v1/probe/result-ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("hello"));
    }

    @Test
    @DisplayName("AC-003: an invalid request body returns 400 with the invalid field named")
    void invalidBody_returnsValidationProblemWithFieldName() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MARKETPLACE_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value(not(org.hamcrest.Matchers.emptyString())));
    }

    @Test
    @DisplayName("AC-008: an unhandled exception returns 500 with the correlation id and no internals")
    void unhandledException_returnsInternalErrorWithoutInternals() throws Exception {
        String correlationId = UUID.randomUUID().toString();

        mockMvc.perform(get("/api/v1/probe/boom").header(CorrelationIdFilter.HEADER, correlationId))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MARKETPLACE_INTERNAL_ERROR"))
                .andExpect(jsonPath("$.instance").value(correlationId))
                .andExpect(header().string(CorrelationIdFilter.HEADER, correlationId))
                .andExpect(content().string(not(containsString("secret detail"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("at com.marketplace"))));
    }

    @RestController
    static class ProbeController {

        private final ResultResponses responses;

        ProbeController(ResultResponses responses) {
            this.responses = responses;
        }

        @GetMapping("/api/v1/probe/result-error")
        ResponseEntity<Object> resultError(HttpServletRequest request) {
            Result<String> result = Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "Listing is gone"));
            return responses.toResponse(result, body -> ResponseEntity.ok(Map.of("value", body)), request);
        }

        @GetMapping("/api/v1/probe/result-ok")
        ResponseEntity<Object> resultOk(HttpServletRequest request) {
            return responses.toResponse(Result.ok("hello"), body -> ResponseEntity.ok(Map.of("value", body)), request);
        }

        record ValidationSample(@NotBlank String name) {
        }

        @PostMapping("/api/v1/probe/validate")
        ResponseEntity<Object> validate(@Valid @RequestBody ValidationSample body) {
            return ResponseEntity.ok(Map.of("name", body.name()));
        }

        @GetMapping("/api/v1/probe/boom")
        ResponseEntity<Object> boom() {
            throw new IllegalStateException("secret detail that must never reach the client");
        }
    }
}
