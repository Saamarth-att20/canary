package dev.canary.backend.service;

import dev.canary.backend.model.SignalSource;

/**
 * Records that an integration received events, for the UI health display
 * ("last event 2m ago", running count).
 *
 * Implemented under the {@code postgres} profile; absent in local (the bootstrap
 * demo doesn't track integration health). {@link IngestionService} looks it up
 * optionally so it works either way.
 *
 * @author Saamarth Attray
 */
public interface IntegrationActivityRecorder {
    void recordEvents(String tenantId, SignalSource source, int count);
}
