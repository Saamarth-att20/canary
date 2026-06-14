package dev.canary.backend.persistence.postgres;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.TenantSecretEntity;
import dev.canary.backend.persistence.jpa.TenantSecretJpaRepository;
import dev.canary.backend.repository.TenantSecretRepository;
import dev.canary.backend.security.crypto.SecretCipher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Postgres-backed {@link TenantSecretRepository}.
 *
 * Secrets are encrypted at rest with {@link SecretCipher} (AES-256-GCM): the value
 * stored in the {@code tenant_secret} table is ciphertext, decrypted only when read
 * back for signature verification. A database dump alone therefore never exposes
 * usable webhook secrets.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("postgres")
public class PostgresTenantSecretRepository implements TenantSecretRepository {

    private final TenantSecretJpaRepository jpa;
    private final SecretCipher cipher;

    public PostgresTenantSecretRepository(TenantSecretJpaRepository jpa, SecretCipher cipher) {
        this.jpa = jpa;
        this.cipher = cipher;
    }

    @Transactional
    public void setSecret(String tenantId, SignalSource source, String secret) {
        jpa.save(TenantSecretEntity.builder()
            .tenantId(tenantId).source(source)
            .secret(cipher.encrypt(secret))   // encrypt before persisting
            .build());
    }

    private Optional<String> lookup(String tenantId, SignalSource source) {
        return jpa.findByTenantIdAndSource(tenantId, source)
            .map(TenantSecretEntity::getSecret)
            .map(cipher::decrypt);            // decrypt on read
    }

    @Override public Optional<String> githubSecret(String t)    { return lookup(t, SignalSource.GITHUB); }
    @Override public Optional<String> jiraSecret(String t)      { return lookup(t, SignalSource.JIRA); }
    @Override public Optional<String> pagerDutySecret(String t) { return lookup(t, SignalSource.PAGERDUTY); }
    @Override public Optional<String> slackSecret(String t)     { return lookup(t, SignalSource.SLACK); }
}
