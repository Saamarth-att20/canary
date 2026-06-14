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
 * Per-tenant, per-source webhook secret used to verify inbound webhook signatures.
 *
 * NOTE (Layer 5 follow-up): these are stored in plaintext for now. Before selling,
 * these must be encrypted at rest (e.g. column encryption or moving to a secrets
 * manager). Tracked as a known gap.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(name = "tenant_secret")
@IdClass(TenantSecretEntity.Key.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TenantSecretEntity {

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private SignalSource source;

    @Column(nullable = false, length = 256)
    private String secret;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private String tenantId;
        private SignalSource source;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(tenantId, key.tenantId) && source == key.source;
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, source);
        }
    }
}
