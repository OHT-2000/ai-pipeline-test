package com.marketplace.platform;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.marketplace.platform.error.GlobalExceptionHandler;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.health.DatabaseProbe;
import com.marketplace.platform.health.HealthController;
import com.marketplace.platform.web.CorrelationIdFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** The database-down path cannot be produced with a running container, so the probe boundary is stubbed. */
@Tag("feature-001")
class HealthControllerTest {

    private final ProblemDetailsFactory problemDetailsFactory = new ProblemDetailsFactory();

    private MockMvc mockMvc(DatabaseProbe probe) {
        HealthController controller = new HealthController(probe, problemDetailsFactory, "test-version");
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(problemDetailsFactory))
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    @DisplayName("AC-001: health returns 503 with db DOWN when the probe reports unavailable")
    void health_returnsServiceUnavailableWithDbDown() throws Exception {
        mockMvc(() -> false).perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.db").value("DOWN"))
                .andExpect(jsonPath("$.code").value("MARKETPLACE_DEPENDENCY_UNAVAILABLE"));
    }

    @Test
    @DisplayName("AC-001: a probe that throws is treated as DOWN, not as a 500")
    void health_probeThrowing_isTreatedAsDown() throws Exception {
        mockMvc(() -> {
            throw new IllegalStateException("connection refused");
        }).perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.db").value("DOWN"));
    }

    @Test
    @DisplayName("AC-001: health reports UP with the version when the probe succeeds")
    void health_returnsUp() throws Exception {
        mockMvc(() -> true).perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.db").value("UP"))
                .andExpect(jsonPath("$.version").value("test-version"));
    }
}
