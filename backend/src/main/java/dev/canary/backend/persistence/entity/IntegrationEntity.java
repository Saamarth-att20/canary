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
import java.time.Instant;
import java.util.Objects;

/**
 * A connected signal source for a tenant. One row per (tenant, source).
 *
 * Creating an integration generates the webhook secret the external tool signs
 * with; the {@code lastEventAt} timestamp is updated by the webhook controller so
 * the UI can show "last received 2m ago" / connection health.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(name = "integration")
@IdClass(IntegrationEntity.Key.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IntegrationEntity {

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private SignalSource source;

    /** ACTIVE once created. Kept as a string for forward-compat with PAUSED/ERROR. */
    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Updated each time a webhook for this source is received. Null = never. */
    @Column(name = "last_event_at")
    private Instant lastEventAt;

    /** Running count of events received, for the UI health display. */
    @Column(name = "event_count", nullable = false)
    private long eventCount;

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
