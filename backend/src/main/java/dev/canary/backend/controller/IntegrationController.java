package dev.canary.backend.controller;

import dev.canary.backend.audit.AuditService;
import dev.canary.backend.audit.ClientIp;
import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.dto.IntegrationDto;
import dev.canary.backend.dto.ServiceMappingDto;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.service.IntegrationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Integration management API consumed by Settings → Integrations.
 *
 * Tenant always comes from the verified token — never from the request body —
 * so a user can only manage their own tenant's integrations. Connect/disconnect/
 * rotate are audited.
 *
 * Postgres-only (mirrors AuthController). The local demo profile pre-wires
 * integrations and doesn't expose management.
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1/integrations")
@Profile("postgres")
public class IntegrationController {

    private final IntegrationService integrations;
    private final AuditService audit;

    public IntegrationController(IntegrationService integrations, AuditService audit) {
        this.integrations = integrations;
        this.audit = audit;
    }

    public record ConnectRequest(SignalSource source) {}
    public record MappingRequest(SignalSource source, String externalId, String serviceId) {}

    @GetMapping
    public List<IntegrationDto> list(@AuthenticationPrincipal AuthPrincipal me) {
        return integrations.list(me.tenantId());
    }

    @PostMapping
    public IntegrationDto connect(
        @AuthenticationPrincipal AuthPrincipal me,
        @RequestBody ConnectRequest req,
        HttpServletRequest http
    ) {
        IntegrationDto dto = integrations.connect(me.tenantId(), req.source());
        audit.success(me.tenantId(), me.userId(), "INTEGRATION_CONNECT", req.source().name(), ClientIp.from(http));
        return dto;
    }

    @PostMapping("/{source}/rotate-secret")
    public IntegrationDto rotateSecret(
        @AuthenticationPrincipal AuthPrincipal me,
        @PathVariable SignalSource source,
        HttpServletRequest http
    ) {
        IntegrationDto dto = integrations.rotateSecret(me.tenantId(), source);
        audit.success(me.tenantId(), me.userId(), "INTEGRATION_ROTATE_SECRET", source.name(), ClientIp.from(http));
        return dto;
    }

    @DeleteMapping("/{source}")
    public void disconnect(
        @AuthenticationPrincipal AuthPrincipal me,
        @PathVariable SignalSource source,
        HttpServletRequest http
    ) {
        integrations.disconnect(me.tenantId(), source);
        audit.success(me.tenantId(), me.userId(), "INTEGRATION_DISCONNECT", source.name(), ClientIp.from(http));
    }

    // ─── mappings ────────────────────────────────────────────────────

    @GetMapping("/mappings")
    public List<ServiceMappingDto> mappings(@AuthenticationPrincipal AuthPrincipal me) {
        return integrations.listMappings(me.tenantId());
    }

    @PostMapping("/mappings")
    public void addMapping(
        @AuthenticationPrincipal AuthPrincipal me,
        @RequestBody MappingRequest req
    ) {
        integrations.addMapping(me.tenantId(), req.source(), req.externalId(), req.serviceId());
    }

    @DeleteMapping("/mappings")
    public void deleteMapping(
        @AuthenticationPrincipal AuthPrincipal me,
        @RequestParam SignalSource source,
        @RequestParam String externalId
    ) {
        integrations.deleteMapping(me.tenantId(), source, externalId);
    }
}
