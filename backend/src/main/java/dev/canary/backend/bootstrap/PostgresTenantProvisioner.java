package dev.canary.backend.bootstrap;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.IntegrationEntity;
import dev.canary.backend.persistence.entity.TenantEntity;
import dev.canary.backend.persistence.entity.UserEntity;
import dev.canary.backend.persistence.jpa.IntegrationJpaRepository;
import dev.canary.backend.persistence.jpa.TenantJpaRepository;
import dev.canary.backend.persistence.jpa.UserJpaRepository;
import dev.canary.backend.persistence.postgres.PostgresTenantSecretRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Postgres tenant provisioner: writes the tenant row, a dev webhook secret for
 * each source, and a demo login user so you can sign in and see the seeded data.
 *
 * @author Saamarth Attray
 */
@Component
@Profile("postgres")
public class PostgresTenantProvisioner implements TenantProvisioner {

    private final TenantJpaRepository tenants;
    private final PostgresTenantSecretRepository secrets;
    private final UserJpaRepository users;
    private final PasswordEncoder encoder;
    private final IntegrationJpaRepository integrations;
    private final dev.canary.backend.billing.SubscriptionService subscriptions;

    public PostgresTenantProvisioner(
        TenantJpaRepository tenants,
        PostgresTenantSecretRepository secrets,
        UserJpaRepository users,
        PasswordEncoder encoder,
        IntegrationJpaRepository integrations,
        dev.canary.backend.billing.SubscriptionService subscriptions
    ) {
        this.tenants = tenants;
        this.secrets = secrets;
        this.users = users;
        this.encoder = encoder;
        this.integrations = integrations;
        this.subscriptions = subscriptions;
    }

    @Override
    @Transactional
    public void provision(String tenantId, String name, String devSecret) {
        if (tenants.existsById(tenantId)) return;
        tenants.save(new TenantEntity(tenantId, name, Instant.now(), true));
        for (SignalSource source : SignalSource.values()) {
            secrets.setSecret(tenantId, source, devSecret);
            // Pre-connect each source so the demo shows active integrations.
            integrations.save(IntegrationEntity.builder()
                .tenantId(tenantId)
                .source(source)
                .status("ACTIVE")
                .createdAt(Instant.now())
                .eventCount(0)
                .build());
        }
        // Demo login: demo@canary.dev / demo12345  → lets you see the seeded data.
        if (!users.existsByEmail("demo@canary.dev")) {
            users.save(UserEntity.builder()
                .userId("u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16))
                .email("demo@canary.dev")
                .passwordHash(encoder.encode("demo12345"))
                .tenantId(tenantId)
                .displayName("Demo Admin")
                .role("ADMIN")
                .createdAt(Instant.now())
                .active(true)
                .build());
        }
        // Demo tenant is on PRO so the seeded 4 integrations sit right at the PRO
        // limit — a clean way to show plan enforcement (a 5th connect is blocked).
        subscriptions.setPlan(tenantId, dev.canary.backend.billing.Plan.PRO, "ACTIVE");
    }
}
