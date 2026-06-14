package dev.canary.backend.service;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.jpa.IntegrationJpaRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Postgres implementation: updates the integration row's last-event timestamp
 * and event count. If no integration row exists yet (e.g. a webhook arrived
 * before the source was formally connected in the UI), it's a no-op — the
 * signal is still ingested; we just don't track health for an unmanaged source.
 *
 * @author Saamarth Attray
 */
@Component
@Profile("postgres")
public class PostgresIntegrationActivityRecorder implements IntegrationActivityRecorder {

    private final IntegrationJpaRepository integrations;

    public PostgresIntegrationActivityRecorder(IntegrationJpaRepository integrations) {
        this.integrations = integrations;
    }

    @Override
    @Transactional
    public void recordEvents(String tenantId, SignalSource source, int count) {
        integrations.findByTenantIdAndSource(tenantId, source).ifPresent(e -> {
            e.setLastEventAt(Instant.now());
            e.setEventCount(e.getEventCount() + count);
            integrations.save(e);
        });
    }
}
