package dev.canary.backend.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A customer organization. Every other row in the system is owned by exactly one
 * tenant, and all queries are scoped by {@code tenantId}. This is the root of the
 * multi-tenancy model.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(name = "tenant")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TenantEntity {

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(nullable = false)
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Soft-delete marker. Disabled tenants keep their data but can't authenticate. */
    @Column(nullable = false)
    private boolean active = true;
}
