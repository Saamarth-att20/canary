package dev.canary.backend.repository;

import dev.canary.backend.model.ServiceMeta;

import java.util.List;
import java.util.Optional;

/**
 * Persistence boundary for {@link ServiceMeta}.
 *
 * @author Saamarth Attray
 */
public interface ServiceMetaRepository {

    List<ServiceMeta> findAllForTenant(String tenantId);

    Optional<ServiceMeta> findOne(String tenantId, String serviceId);

    void save(ServiceMeta meta);
}
