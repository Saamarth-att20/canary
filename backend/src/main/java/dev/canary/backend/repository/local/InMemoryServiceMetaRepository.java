package dev.canary.backend.repository.local;

import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.repository.ServiceMetaRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory {@link ServiceMetaRepository}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("local")
public class InMemoryServiceMetaRepository implements ServiceMetaRepository {

    private final Map<String, Map<String, ServiceMeta>> byTenant = new ConcurrentHashMap<>();

    @Override
    public List<ServiceMeta> findAllForTenant(String tenantId) {
        var inner = byTenant.get(tenantId);
        return inner == null ? List.of() : List.copyOf(inner.values());
    }

    @Override
    public Optional<ServiceMeta> findOne(String tenantId, String serviceId) {
        var inner = byTenant.get(tenantId);
        return inner == null ? Optional.empty() : Optional.ofNullable(inner.get(serviceId));
    }

    @Override
    public void save(ServiceMeta meta) {
        byTenant.computeIfAbsent(meta.getTenantId(), k -> new ConcurrentHashMap<>())
            .put(meta.getServiceId(), meta);
    }
}
