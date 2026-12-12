package com.mergeconflictlab;

import com.mergeconflictlab.controller.HealthController;
import com.mergeconflictlab.dto.HealthResponse;
import com.mergeconflictlab.service.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @Test
    void shouldReturnOkWhenDatabaseIsUp() throws Exception {
        HealthResponse healthy = new HealthResponse(
                "UP",
                "MergeConflict Lab Backend",
                "UP",
                "mergeconflict_lab",
                "Backend and MySQL database connection are healthy.",
                Instant.now()
        );
        given(healthService.checkHealth()).willReturn(healthy);

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.databaseName").value("mergeconflict_lab"));
    }

    @Test
    void shouldReturnServiceUnavailableWhenDatabaseIsDown() throws Exception {
        HealthResponse degraded = new HealthResponse(
                "DEGRADED",
                "MergeConflict Lab Backend",
                "DOWN",
                "unavailable",
                "Database connection failed",
                Instant.now()
        );
        given(healthService.checkHealth()).willReturn(degraded);

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.database").value("DOWN"));
    }
}
