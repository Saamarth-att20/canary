package dev.canary.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import dev.canary.backend.agent.AgentExplainService;
import dev.canary.backend.agent.AgentResponseSanitizer;
import dev.canary.backend.auth.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Agent-facing explain endpoint. GET /v1/explain/{serviceId}
 * Calls Claude to generate narrative + recommended actions. Falls back to rule-based.
 * Requires X-Canary-Api-Key with READ scope. Counts against Anthropic cap.
 * @author Saamarth Attray
 */
@Slf4j
@RestController
@RequestMapping("/v1/explain")
@RequiredArgsConstructor
public class ExplainController {

    private final AgentExplainService    agentExplainService;
    private final AgentResponseSanitizer sanitizer;

    @GetMapping("/{serviceId}")
    public ResponseEntity<JsonNode> explain(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable String serviceId) {
        log.debug("Agent explain: tenant={} service={}", principal.tenantId(), serviceId);
        return ResponseEntity.ok(sanitizer.sanitize(agentExplainService.explain(principal.tenantId(), serviceId)));
    }
}
