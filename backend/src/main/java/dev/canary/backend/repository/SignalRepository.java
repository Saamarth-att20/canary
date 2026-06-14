package dev.canary.backend.repository;

import dev.canary.backend.model.Signal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence boundary for {@link Signal}. The default implementation writes to
 * DynamoDB; a {@code FakeSignalRepository} backs the {@code local} profile and
 * the unit tests.
 *
 * @author Saamarth Attray
 */
public interface SignalRepository {

    void save(Signal signal);

    void saveAll(List<Signal> signals);

    /**
     * Query signals for a service within a time range.
     * Used by the feature extractor to assemble a rolling window.
     */
    List<Signal> findRange(String tenantId, String serviceId, Instant from, Instant to);

    /** Count signals ingested for a tenant since {@code since}. */
    long countSince(String tenantId, Instant since);

    /** Timestamp of the most recent ingested signal for the tenant. */
    Optional<Instant> findLastIngestion(String tenantId);
}
