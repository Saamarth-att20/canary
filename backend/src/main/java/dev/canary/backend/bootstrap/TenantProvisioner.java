package dev.canary.backend.bootstrap;

/**
 * Provisions a tenant's baseline rows (the tenant record + dev webhook secrets).
 * Only meaningful where there's a real datastore — implemented under the
 * {@code postgres} profile. The in-memory profile has no bean, and the bootstrap
 * skips provisioning gracefully.
 *
 * @author Saamarth Attray
 */
public interface TenantProvisioner {
    void provision(String tenantId, String name, String devSecret);
}
