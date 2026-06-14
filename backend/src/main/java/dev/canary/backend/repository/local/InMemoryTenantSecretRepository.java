package dev.canary.backend.repository.local;

import dev.canary.backend.repository.TenantSecretRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * In-memory {@link TenantSecretRepository} for {@code local} dev. Returns a
 * single dev secret for every tenant — useful for testing webhook signatures
 * end-to-end with curl + openssl.
 *
 * Override via env var: {@code CANARY_DEV_WEBHOOK_SECRET=...}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("local")
public class InMemoryTenantSecretRepository implements TenantSecretRepository {

    private static final String DEFAULT_SECRET = "dev-secret";

    private final String secret = System.getenv().getOrDefault("CANARY_DEV_WEBHOOK_SECRET", DEFAULT_SECRET);

    @Override public Optional<String> githubSecret(String tenantId)    { return Optional.of(secret); }
    @Override public Optional<String> jiraSecret(String tenantId)      { return Optional.of(secret); }
    @Override public Optional<String> pagerDutySecret(String tenantId) { return Optional.of(secret); }
    @Override public Optional<String> slackSecret(String tenantId)     { return Optional.of(secret); }
}
