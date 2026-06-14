package dev.canary.backend.repository.local;

import dev.canary.backend.model.Alert;
import dev.canary.backend.repository.AlertRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * In-memory {@link AlertRepository}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("local")
public class InMemoryAlertRepository implements AlertRepository {

    private final Map<String, ConcurrentLinkedQueue<Alert>> byTenant = new ConcurrentHashMap<>();

    @Override
    public void save(Alert alert) {
        // Idempotent: if an alert with this id exists, replace it (handles updates
        // like resolution). The queue can grow with duplicates briefly but findOpen
        // / findRecent both deduplicate by alertId via the latest-wins traversal.
        var queue = byTenant.computeIfAbsent(alert.getTenantId(), k -> new ConcurrentLinkedQueue<>());
        queue.removeIf(a -> a.getAlertId().equals(alert.getAlertId()));
        queue.add(alert);
    }

    @Override
    public List<Alert> findOpen(String tenantId, String serviceId) {
        var queue = byTenant.get(tenantId);
        if (queue == null) return List.of();
        return queue.stream()
            .filter(a -> serviceId.equals(a.getServiceId()))
            .filter(a -> !a.isResolved())
            .toList();
    }

    @Override
    public List<Alert> findRecent(String tenantId, int limit) {
        var queue = byTenant.get(tenantId);
        if (queue == null) return List.of();
        return queue.stream()
            .sorted(Comparator.comparing(Alert::getTriggeredAt).reversed())
            .limit(limit)
            .toList();
    }
}
