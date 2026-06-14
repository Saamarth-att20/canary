package dev.canary.backend.repository.local;

import dev.canary.backend.model.Signal;
import dev.canary.backend.repository.SignalRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * In-memory {@link SignalRepository} for the {@code local} profile.
 * Thread-safe; uses concurrent collections so async ingestion is well-behaved.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("local")
public class InMemorySignalRepository implements SignalRepository {

    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<Signal>> byTenant = new ConcurrentHashMap<>();

    @Override
    public void save(Signal signal) {
        byTenant.computeIfAbsent(signal.getTenantId(), k -> new ConcurrentLinkedQueue<>()).add(signal);
    }

    @Override
    public void saveAll(List<Signal> signals) {
        for (Signal s : signals) save(s);
    }

    @Override
    public List<Signal> findRange(String tenantId, String serviceId, Instant from, Instant to) {
        ConcurrentLinkedQueue<Signal> queue = byTenant.get(tenantId);
        if (queue == null) return List.of();
        return queue.stream()
            .filter(s -> serviceId.equals(s.getServiceId()))
            .filter(s -> !s.getTimestamp().isBefore(from) && !s.getTimestamp().isAfter(to))
            .toList();
    }

    @Override
    public long countSince(String tenantId, Instant since) {
        ConcurrentLinkedQueue<Signal> queue = byTenant.get(tenantId);
        if (queue == null) return 0;
        return queue.stream().filter(s -> s.getTimestamp().isAfter(since)).count();
    }

    @Override
    public Optional<Instant> findLastIngestion(String tenantId) {
        ConcurrentLinkedQueue<Signal> queue = byTenant.get(tenantId);
        if (queue == null) return Optional.empty();
        return queue.stream().map(Signal::getTimestamp).max(Instant::compareTo);
    }
}
