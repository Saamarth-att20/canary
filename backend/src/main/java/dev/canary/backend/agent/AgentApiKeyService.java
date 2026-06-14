package dev.canary.backend.agent;

import dev.canary.backend.security.ApiKeyScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Manages agent API keys: generation (BCrypt hash only), verification, revocation,
 * and immutable audit logging for every /v1/act call.
 * @author Saamarth Attray
 */
@Slf4j
@Service
@Profile("postgres")
@RequiredArgsConstructor
public class AgentApiKeyService {

    private static final String KEY_PREFIX_LITERAL = "cnry_";
    private static final int    RAW_HEX_LENGTH     = 32;
    private static final int    DISPLAY_PREFIX_LEN  = 9;

    private final AgentApiKeyRepository      keyRepository;
    private final AgentActionAuditRepository auditRepository;
    private final BCryptPasswordEncoder      passwordEncoder;
    private final SecureRandom               secureRandom;

    @Transactional
    public IssuedKey issueKey(String tenantId, String label, ApiKeyScope scope, AgentApiKeyEntity.RateTier rateTier) {
        String rawKey  = generateRawKey();
        String hash    = passwordEncoder.encode(rawKey);
        String prefix  = rawKey.substring(0, DISPLAY_PREFIX_LEN);
        AgentApiKeyEntity saved = keyRepository.save(
            AgentApiKeyEntity.builder()
                .tenantId(tenantId).label(label).keyHash(hash)
                .keyPrefix(prefix).scope(scope).rateTier(rateTier).build());
        log.info("Issued agent key id={} prefix={} scope={} tenant={}", saved.getId(), prefix, scope, tenantId);
        return new IssuedKey(saved, rawKey);
    }

    @Transactional(readOnly = true)
    public Optional<AgentApiKeyEntity> verify(String tenantId, String rawKey) {
        if (rawKey == null || !rawKey.startsWith(KEY_PREFIX_LITERAL)) return Optional.empty();
        return keyRepository.findByTenantIdAndRevokedFalse(tenantId).stream()
                .filter(k -> passwordEncoder.matches(rawKey, k.getKeyHash()))
                .findFirst();
    }

    @Transactional
    public boolean revokeKey(String tenantId, Long keyId, String reason) {
        int updated = keyRepository.revokeById(keyId, tenantId, Instant.now(), reason);
        if (updated > 0) { log.info("Revoked key id={} tenant={}", keyId, tenantId); return true; }
        return false;
    }

    @Transactional
    public void recordAction(String tenantId, AgentApiKeyEntity keyEntity, String actionType,
                              String serviceId, String requestPayload,
                              AgentActionAuditEntity.Outcome outcome, String failureReason) {
        auditRepository.save(AgentActionAuditEntity.builder()
            .tenantId(tenantId)
            .apiKeyId(keyEntity != null ? keyEntity.getId() : null)
            .keyPrefix(keyEntity != null ? keyEntity.getKeyPrefix() : null)
            .actionType(actionType).serviceId(serviceId)
            .requestPayload(requestPayload != null ? requestPayload : "{}")
            .outcome(outcome.value()).failureReason(failureReason).build());
        log.info("Audit: tenant={} action={} service={} outcome={}", tenantId, actionType, serviceId, outcome);
    }

    @Transactional
    public void recordSuccess(String tenantId, AgentApiKeyEntity keyEntity, String actionType,
                               String serviceId, String requestPayload) {
        recordAction(tenantId, keyEntity, actionType, serviceId, requestPayload,
                AgentActionAuditEntity.Outcome.SUCCESS, null);
    }

    @Transactional
    public void touchLastUsed(String tenantId, Long keyId) {
        keyRepository.touchLastUsed(keyId, tenantId, Instant.now());
    }

    @Transactional(readOnly = true)
    public List<AgentApiKeyEntity> listKeys(String tenantId) {
        return keyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    @Transactional(readOnly = true)
    public List<AgentActionAuditEntity> recentAudit(String tenantId) {
        return auditRepository.findByTenantIdOrderByExecutedAtDesc(tenantId);
    }

    private String generateRawKey() {
        byte[] bytes = new byte[RAW_HEX_LENGTH / 2];
        secureRandom.nextBytes(bytes);
        return KEY_PREFIX_LITERAL + HexFormat.of().formatHex(bytes);
    }

    public record IssuedKey(AgentApiKeyEntity entity, String rawKey) {}
}
