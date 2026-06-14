package dev.canary.backend.service;

import dev.canary.backend.dto.IntegrationDto;
import dev.canary.backend.dto.ServiceMappingDto;
import dev.canary.backend.exception.BadRequestException;
import dev.canary.backend.exception.ResourceNotFoundException;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.IntegrationEntity;
import dev.canary.backend.persistence.entity.ServiceMappingEntity;
import dev.canary.backend.persistence.jpa.IntegrationJpaRepository;
import dev.canary.backend.persistence.jpa.ServiceMappingJpaRepository;
import dev.canary.backend.persistence.postgres.PostgresTenantSecretRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manages a tenant's integrations: connecting a source (which mints a webhook
 * secret), listing them with health info, disconnecting, and editing the
 * external-id → service mappings that route incoming signals.
 *
 * Postgres-only — integrations need persistence. The local profile is the
 * pre-wired demo and doesn't expose this UI.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class IntegrationService {

    private static final Logger log = LoggerFactory.getLogger(IntegrationService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final IntegrationJpaRepository integrations;
    private final ServiceMappingJpaRepository mappings;
    private final ServiceMetaRepository services;
    private final PostgresTenantSecretRepository secrets;
    private final dev.canary.backend.billing.PlanLimitService planLimits;
    private final String publicBaseUrl;

    public IntegrationService(
        IntegrationJpaRepository integrations,
        ServiceMappingJpaRepository mappings,
        ServiceMetaRepository services,
        PostgresTenantSecretRepository secrets,
        dev.canary.backend.billing.PlanLimitService planLimits,
        @Value("${canary.public-base-url:http://localhost:8080}") String publicBaseUrl
    ) {
        this.integrations = integrations;
        this.mappings = mappings;
        this.services = services;
        this.secrets = secrets;
        this.planLimits = planLimits;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Transactional(readOnly = true)
    public List<IntegrationDto> list(String tenantId) {
        Map<SignalSource, Long> mappingCounts = mappings.findByTenantId(tenantId).stream()
            .collect(Collectors.groupingBy(ServiceMappingEntity::getSource, Collectors.counting()));

        return integrations.findByTenantId(tenantId).stream()
            .map(e -> toDto(e, null, mappingCounts.getOrDefault(e.getSource(), 0L).intValue()))
            .collect(Collectors.toList());
    }

    /**
     * Connect a source. Generates a fresh webhook secret and returns it once (it
     * won't appear in subsequent list calls). Re-connecting an existing source
     * rotates the secret.
     */
    @Transactional
    public IntegrationDto connect(String tenantId, SignalSource source) {
        boolean isNew = integrations.findByTenantIdAndSource(tenantId, source).isEmpty();
        // Only a brand-new connection counts against the plan limit; re-connecting
        // an existing source (to rotate its secret) does not.
        if (isNew) {
            planLimits.checkCanAddIntegration(tenantId);
        }

        String secret = generateSecret();
        secrets.setSecret(tenantId, source, secret);

        IntegrationEntity entity = integrations.findByTenantIdAndSource(tenantId, source)
            .orElseGet(() -> IntegrationEntity.builder()
                .tenantId(tenantId)
                .source(source)
                .createdAt(Instant.now())
                .eventCount(0)
                .build());
        entity.setStatus("ACTIVE");
        integrations.save(entity);

        log.info("Integration connected: tenant={} source={}", tenantId, source);
        return toDto(entity, secret, 0);
    }

    @Transactional
    public void disconnect(String tenantId, SignalSource source) {
        IntegrationEntity entity = integrations.findByTenantIdAndSource(tenantId, source)
            .orElseThrow(() -> new ResourceNotFoundException("Integration not connected: " + source));
        integrations.delete(entity);
        log.info("Integration disconnected: tenant={} source={}", tenantId, source);
    }

    /** Reveal (rotate) the secret for an existing integration. */
    @Transactional
    public IntegrationDto rotateSecret(String tenantId, SignalSource source) {
        IntegrationEntity entity = integrations.findByTenantIdAndSource(tenantId, source)
            .orElseThrow(() -> new ResourceNotFoundException("Integration not connected: " + source));
        String secret = generateSecret();
        secrets.setSecret(tenantId, source, secret);
        return toDto(entity, secret, 0);
    }

    // ─── service mappings ────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ServiceMappingDto> listMappings(String tenantId) {
        Map<String, String> serviceNames = services.findAllForTenant(tenantId).stream()
            .collect(Collectors.toMap(s -> s.getServiceId(), s -> s.getName(), (a, b) -> a));

        return mappings.findByTenantId(tenantId).stream()
            .map(m -> ServiceMappingDto.builder()
                .source(m.getSource())
                .externalId(m.getExternalId())
                .serviceId(m.getServiceId())
                .serviceName(serviceNames.getOrDefault(m.getServiceId(), m.getServiceId()))
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public void addMapping(String tenantId, SignalSource source, String externalId, String serviceId) {
        if (externalId == null || externalId.isBlank()) {
            throw new BadRequestException("External identifier is required.");
        }
        if (services.findOne(tenantId, serviceId).isEmpty()) {
            throw new BadRequestException("Unknown service: " + serviceId);
        }
        mappings.save(ServiceMappingEntity.builder()
            .tenantId(tenantId).source(source).externalId(externalId.trim()).serviceId(serviceId)
            .build());
    }

    @Transactional
    public void deleteMapping(String tenantId, SignalSource source, String externalId) {
        mappings.deleteById(new ServiceMappingEntity.Key(tenantId, source, externalId));
    }

    // ─── helpers ─────────────────────────────────────────────────────

    private IntegrationDto toDto(IntegrationEntity e, String secret, int mappingCount) {
        return IntegrationDto.builder()
            .source(e.getSource())
            .status(e.getStatus())
            .webhookUrl(webhookUrl(e.getTenantId(), e.getSource()))
            .secret(secret)
            .createdAt(e.getCreatedAt())
            .lastEventAt(e.getLastEventAt())
            .eventCount(e.getEventCount())
            .mappingCount(mappingCount)
            .build();
    }

    private String webhookUrl(String tenantId, SignalSource source) {
        return publicBaseUrl + "/api/v1/webhooks/" + source.name().toLowerCase() + "?tenantId=" + tenantId;
    }

    /** 32 bytes of CSPRNG entropy, URL-safe base64 — strong enough for HMAC signing. */
    private String generateSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
