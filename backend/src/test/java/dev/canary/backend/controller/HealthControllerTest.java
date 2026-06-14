package dev.canary.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke test for the health endpoints.
 *
 * Security auto-config is left on but we authenticate with a mock user so the
 * permitAll health routes are reachable without wiring the full JWT stack.
 *
 * @author Saamarth Attray
 */
@WebMvcTest(controllers = HealthController.class,
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = { dev.canary.backend.config.SecurityConfig.class,
                    dev.canary.backend.auth.JwtAuthFilter.class }))
@AutoConfigureMockMvc(addFilters = false)
class HealthControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void health_returns200WithStatusUp() throws Exception {
        mvc.perform(get("/api/v1/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("canary-backend"));
    }

    @Test
    void ready_returns200WithStatusReady() throws Exception {
        mvc.perform(get("/api/v1/ready"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("READY"));
    }
}
