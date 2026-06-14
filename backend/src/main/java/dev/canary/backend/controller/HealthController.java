package dev.canary.backend.controller;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;

/**
 * Liveness + readiness endpoints, plus a public client-config endpoint the
 * frontend uses to discover whether auth is enforced (so the same frontend build
 * works against both the auth-free local profile and the authenticated postgres
 * profile).
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final boolean authRequired;

    public HealthController(Environment env) {
        // Auth is enforced on every profile except the in-memory local demo.
        this.authRequired = !Arrays.asList(env.getActiveProfiles()).contains("local");
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
            "status", "UP",
            "service", "canary-backend",
            "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/ready")
    public Map<String, Object> ready() {
        return Map.of("status", "READY", "timestamp", Instant.now().toString());
    }

    /**
     * Public, unauthenticated. Lets the frontend decide whether to show the login
     * screen. Returns the minimum needed — nothing sensitive.
     */
    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of(
            "authRequired", authRequired,
            "product", "Canary"
        );
    }
}
