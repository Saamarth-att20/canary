package dev.canary.backend.controller;

import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.persistence.entity.AuditLogEntity;
import dev.canary.backend.persistence.jpa.AuditLogJpaRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Read-only access to the tenant's audit trail. Tenant scoped via the token.
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1/audit")
@Profile("postgres")
public class AuditController {

    private final AuditLogJpaRepository repo;

    public AuditController(AuditLogJpaRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<Map<String, Object>> recent(
        @AuthenticationPrincipal AuthPrincipal me,
        @RequestParam(defaultValue = "50") int limit
    ) {
        int capped = Math.min(Math.max(limit, 1), 200);
        return repo.findByTenantIdOrderByCreatedAtDesc(me.tenantId(), PageRequest.of(0, capped))
            .stream()
            .map(this::toDto)
            .toList();
    }

    private Map<String, Object> toDto(AuditLogEntity e) {
        // Use a HashMap-friendly builder since values can be null (actor, ip).
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("action", e.getAction());
        m.put("target", e.getTarget());
        m.put("outcome", e.getOutcome());
        m.put("actorUserId", e.getActorUserId());
        m.put("ipAddress", e.getIpAddress());
        m.put("createdAt", e.getCreatedAt() != null ? e.getCreatedAt().toString() : null);
        return m;
    }
}
