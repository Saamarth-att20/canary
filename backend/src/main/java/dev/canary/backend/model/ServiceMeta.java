package dev.canary.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Service metadata — the canonical record of a tracked service.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceMeta {
    private String tenantId;
    private String serviceId;
    private String name;
    private String team;
    private String description;
}
