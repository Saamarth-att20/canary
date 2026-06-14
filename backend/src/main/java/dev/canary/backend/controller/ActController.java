package dev.canary.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import dev.canary.backend.agent.*;
import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.security.ScopeEnforcementFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Agent action endpoint. POST /v1/act
 * Requires X-Canary-Api-Key with ACT scope. Every call is audit-logged.
 * Always returns 200 — success field tells agent whether action worked.
 * @author Saamarth Attray
 */
@Slf4j
@RestController
@Profile("postgres")
@RequestMapping("/v1/act")
@RequiredArgsConstructor
public class ActController {

    private final AgentActService        agentActService;
    private final AgentApiKeyService     agentApiKeyService;
    private final AgentResponseSanitizer sanitizer;

    @PostMapping
    public ResponseEntity<JsonNode> act(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody ActTypes.ActRequest request,
            HttpServletRequest httpReq) {
        log.info("Agent action: tenant={} action={} service={}", principal.tenantId(), request.actionType(), request.serviceId());
        AgentApiKeyEntity keyEntity = resolveKey(principal, httpReq);
        ActTypes.ActResponse result = agentActService.execute(principal.tenantId(), keyEntity, request);
        return ResponseEntity.ok(sanitizer.sanitize(result));
    }

    private AgentApiKeyEntity resolveKey(AuthPrincipal principal, HttpServletRequest req) {
        try {
            Object attr = req.getAttribute(ScopeEnforcementFilter.SCOPE_ATTRIBUTE + ".entity");
            if (attr instanceof AgentApiKeyEntity e) return e;
            String rawKey = req.getHeader("X-Canary-Api-Key");
            if (rawKey != null && rawKey.length() >= 9) {
                String prefix = rawKey.substring(0, 9);
                return agentApiKeyService.listKeys(principal.tenantId()).stream()
                    .filter(k -> k.getKeyPrefix().equals(prefix) && !k.isRevoked())
                    .findFirst().orElse(null);
            }
        } catch (Exception e) { log.warn("Could not resolve key entity: {}", e.getMessage()); }
        return null;
    }
}
