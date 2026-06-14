package dev.canary.backend.repository.local;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.repository.ServiceMappingRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory {@link ServiceMappingRepository}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("local")
public class InMemoryServiceMappingRepository implements ServiceMappingRepository {

    private final Map<String, String> mappings = new ConcurrentHashMap<>();

    @Override
    public void register(String tenantId, SignalSource source, String externalId, String serviceId) {
        mappings.put(key(tenantId, source, externalId), serviceId);
    }

    @Override
    public Optional<String> findServiceId(String tenantId, SignalSource source, String externalId) {
        return Optional.ofNullable(mappings.get(key(tenantId, source, externalId)));
    }

    private String key(String tenantId, SignalSource source, String externalId) {
        return tenantId + "#" + source + "#" + externalId;
    }
}
