package dev.canary.backend.persistence.entity;

import dev.canary.backend.model.SignalSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Objects;

/**
 * Maps an external identifier (GitHub repo, Jira project, PagerDuty service,
 * Slack channel) to a canonical Canary service id, within a tenant.
 *
 * Composite key (tenant_id, source, external_id).
 *
 * @author Saamarth Attray
 */
@Entity
@Table(name = "service_mapping")
@IdClass(ServiceMappingEntity.Key.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceMappingEntity {

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private SignalSource source;

    @Id
    @Column(name = "external_id", length = 256)
    private String externalId;

    @Column(name = "service_id", nullable = false, length = 64)
    private String serviceId;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private String tenantId;
        private SignalSource source;
        private String externalId;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(tenantId, key.tenantId)
                && source == key.source
                && Objects.equals(externalId, key.externalId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, source, externalId);
        }
    }
}
