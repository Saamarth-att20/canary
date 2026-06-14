package dev.canary.backend.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Persistent service metadata. Composite primary key (tenant_id, service_id):
 * a service id is only unique within a tenant.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(name = "service")
@IdClass(ServiceEntity.Key.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceEntity {

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Id
    @Column(name = "service_id", length = 64)
    private String serviceId;

    @Column(nullable = false)
    private String name;

    @Column(length = 128)
    private String team;

    @Column(length = 512)
    private String description;

    /** Composite key class required by JPA for @IdClass. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private String tenantId;
        private String serviceId;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(tenantId, key.tenantId) && Objects.equals(serviceId, key.serviceId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, serviceId);
        }
    }
}
