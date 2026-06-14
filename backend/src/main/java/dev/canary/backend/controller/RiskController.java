package dev.canary.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import dev.canary.backend.agent.AgentResponseSanitizer;
import dev.canary.backend.agent.AgentRiskService;
import dev.canary.backend.agent.RiskResponse;
import dev.canary.backend.auth.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Agent-facing risk endpoint. GET /v1/risk/{serviceId} and GET /v1/risk?services=a,b,c
 * Requires X-Canary-Api-Key with READ scope.
 * @author Saamarth Attray
 */
@Slf4j
@RestController
@RequestMapping("/v1/risk")
@RequiredArgsConstructor
public class RiskController {

    private final AgentRiskService       agentRiskService;
    private final AgentResponseSanitizer sanitizer;

    @GetMapping("/{serviceId}")
    public ResponseEntity<JsonNode> scoreService(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String serviceId,
            @RequestParam(required = false, defaultValue = "false") boolean analysis) {
        log.debug("Agent risk: tenant={} service={}", principal.tenantId(), serviceId);
        RiskResponse risk = agentRiskService.score(principal.tenantId(), serviceId);
        return ResponseEntity.ok(sanitizer.sanitize(risk));
    }

    @GetMapping
    public ResponseEntity<JsonNode> scoreFleet(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam String services) {
        List<String> ids = List.of(services.split(",")).stream()
            .map(String::trim).filter(s -> !s.isBlank()).limit(20).toList();
        if (ids.isEmpty()) return ResponseEntity.badRequest()
            .body(sanitizer.sanitize(Map.of("error", "invalid_request", "message", "services param required.")));
        log.debug("Agent fleet risk: tenant={} services={}", principal.tenantId(), ids);
        List<RiskResponse> fleet = agentRiskService.scoreFleet(principal.tenantId(), ids);
        return ResponseEntity.ok(sanitizer.sanitize(fleet));
    }
}
