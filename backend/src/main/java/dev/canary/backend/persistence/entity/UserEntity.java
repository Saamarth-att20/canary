package dev.canary.backend.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * An application user. Every user belongs to exactly one tenant; that tenant id
 * is what gets embedded in the user's JWT and used to scope every query they make.
 *
 * Passwords are stored as BCrypt hashes — never plaintext.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(
    name = "app_user",
    indexes = { @Index(name = "idx_user_email", columnList = "email", unique = true) }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEntity {

    @Id
    @Column(name = "user_id", length = 64)
    private String userId;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "display_name", length = 128)
    private String displayName;

    /** Coarse role within the tenant. ADMIN can manage integrations/users; MEMBER is read-mostly. */
    @Column(nullable = false, length = 16)
    private String role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;
}
