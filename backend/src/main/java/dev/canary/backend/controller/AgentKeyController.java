package dev.canary.backend.controller;

import dev.canary.backend.agent.*;
import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.security.ApiKeyScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * REST endpoints for agent API key management. Requires human JWT.
 * POST /api/v1/agent-keys, GET /api/v1/agent-keys,
 * DELETE /api/v1/agent-keys/{id}, GET /api/v1/agent-keys/audit
 * @author Saamarth Attray
 */
@Slf4j
@RestController
@Profile("postgres")
@RequestMapping("/api/v1/agent-keys")
@RequiredArgsConstructor
public class AgentKeyController {

    private final AgentApiKeyService     agentApiKeyService;

    @PostMapping
    public ResponseEntity<Map<String, Object>> issueKey(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody IssueKeyRequest request) {
        AgentApiKeyService.IssuedKey issued = agentApiKeyService.issueKey(
            principal.tenantId(), request.label(),
            ApiKeyScope.fromString(request.scope()),
            rateTierFrom(request.rateTier()));
        Map<String, Object> body = Map.of(
            "id",        issued.entity().getId(),
            "label",     issued.entity().getLabel(),
            "keyPrefix", issued.entity().getKeyPrefix(),
            "scope",     issued.entity().getScope().name(),
            "rateTier",  issued.entity().getRateTier().name(),
            "rawKey",    issued.rawKey(),
            "createdAt", issued.entity().getCreatedAt(),
            "warning",   "Store this key now. It will not be shown again."
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listKeys(@AuthenticationPrincipal AuthPrincipal principal) {
        List<Map<String, Object>> keys = agentApiKeyService.listKeys(principal.tenantId())
            .stream().map(k -> Map.<String, Object>of(
                "id", k.getId(), "label", k.getLabel(), "keyPrefix", k.getKeyPrefix(),
                "scope", k.getScope().name(), "rateTier", k.getRateTier().name(),
                "revoked", k.isRevoked(), "createdAt", k.getCreatedAt(),
                "lastUsedAt", k.getLastUsedAt() != null ? k.getLastUsedAt().toString() : "never"
            )).toList();
        return ResponseEntity.ok(keys);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> revokeKey(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "Revoked by user") String reason) {
        boolean revoked = agentApiKeyService.revokeKey(principal.tenantId(), id, reason);
        if (!revoked) return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(Map.of("error", "not_found", "message", "Key not found or already revoked."));
        return ResponseEntity.ok(Map.of("revoked", true, "keyId", id, "revokedAt", Instant.now().toString()));
    }

    @GetMapping("/audit")
    public ResponseEntity<List<Map<String, Object>>> recentAudit(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false, defaultValue = "50") int limit) {
        int safe = Math.min(Math.max(limit, 1), 200);
        List<Map<String, Object>> entries = agentApiKeyService.recentAudit(principal.tenantId())
            .stream().limit(safe).map(a -> Map.<String, Object>of(
                "id", a.getId(), "keyPrefix", a.getKeyPrefix() != null ? a.getKeyPrefix() : "unknown",
                "actionType", a.getActionType(), "serviceId", a.getServiceId() != null ? a.getServiceId() : "",
                "outcome", a.getOutcome(), "executedAt", a.getExecutedAt()
            )).toList();
        return ResponseEntity.ok(entries);
    }

    private AgentApiKeyEntity.RateTier rateTierFrom(String v) {
        if (v == null || v.isBlank()) return AgentApiKeyEntity.RateTier.STANDARD;
        try { return AgentApiKeyEntity.RateTier.valueOf(v.toUpperCase()); }
        catch (IllegalArgumentException e) { return AgentApiKeyEntity.RateTier.STANDARD; }
    }

    public record IssueKeyRequest(
        @NotBlank @Size(min = 1, max = 128) String label,
        String scope, String rateTier
    ) {}
}
