package dev.canary.backend.repository;

import java.util.Optional;

/**
 * Tenant secret lookup. Backed by AWS Secrets Manager in production with a
 * 5-minute in-process cache; backed by a static map in the {@code local} profile.
 *
 * @author Saamarth Attray
 */
public interface TenantSecretRepository {
    Optional<String> githubSecret(String tenantId);
    Optional<String> jiraSecret(String tenantId);
    Optional<String> pagerDutySecret(String tenantId);
    Optional<String> slackSecret(String tenantId);
}
