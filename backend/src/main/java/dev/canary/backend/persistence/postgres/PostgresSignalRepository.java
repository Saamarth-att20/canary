package dev.canary.backend.persistence.postgres;

import dev.canary.backend.model.Signal;
import dev.canary.backend.persistence.jpa.SignalJpaRepository;
import dev.canary.backend.repository.SignalRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Postgres-backed {@link SignalRepository}. Active under the {@code postgres} profile.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("postgres")
public class PostgresSignalRepository implements SignalRepository {

    private final SignalJpaRepository jpa;

    public PostgresSignalRepository(SignalJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void save(Signal signal) {
        jpa.save(EntityMapper.toEntity(signal));
    }

    @Override
    @Transactional
    public void saveAll(List<Signal> signals) {
        jpa.saveAll(signals.stream().map(EntityMapper::toEntity).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Signal> findRange(String tenantId, String serviceId, Instant from, Instant to) {
        return jpa.findByTenantIdAndServiceIdAndTimestampBetween(tenantId, serviceId, from, to)
            .stream().map(EntityMapper::toModel).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countSince(String tenantId, Instant since) {
        return jpa.countByTenantIdAndTimestampAfter(tenantId, since);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> findLastIngestion(String tenantId) {
        return Optional.ofNullable(jpa.findMaxTimestamp(tenantId));
    }
}
