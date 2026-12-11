package com.marketplace.platform;

import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.marketplace.platform.web.CorrelationIdFilter;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@Tag("feature-001")
class HealthEndpointTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("AC-001: health reports UP when the database is reachable")
    void health_returnsUpWithDbUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.db").value("UP"));
    }

    @Test
    @DisplayName("AC-002: unknown path returns problem+json with a registered code and no internals")
    void unknownPath_returnsProblemJsonWithoutInternals() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MARKETPLACE_NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value(not(emptyString())))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("Exception"))))
                .andExpect(content().string(not(containsString("at com.marketplace"))));
    }

    @Test
    @DisplayName("AC-003: a wrongly typed parameter returns 400 with field errors")
    void wrongParameterType_returnsValidationProblem() throws Exception {
        mockMvc.perform(get("/api/v1/health").param("verbose", "not-a-boolean"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MARKETPLACE_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("verbose"))
                .andExpect(jsonPath("$.errors[0].message").value(not(emptyString())));
    }

    @Test
    @DisplayName("AC-002/AC-008: correlation id from the client is echoed and used as instance")
    void clientCorrelationId_isEchoedAndUsedAsInstance() throws Exception {
        String correlationId = UUID.randomUUID().toString();

        mockMvc.perform(get("/api/v1/does-not-exist").header(CorrelationIdFilter.HEADER, correlationId))
                .andExpect(status().isNotFound())
                .andExpect(header().string(CorrelationIdFilter.HEADER, correlationId))
                .andExpect(jsonPath("$.instance").value(correlationId));
    }

    @Test
    @DisplayName("AC-002: a generated correlation id has the documented shape and is echoed")
    void generatedCorrelationId_isEchoed() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER, matchesPattern("corr-[0-9a-f-]{36}")));
    }
}
