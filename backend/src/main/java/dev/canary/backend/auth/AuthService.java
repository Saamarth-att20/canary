package dev.canary.backend.auth;

import dev.canary.backend.exception.BadRequestException;
import dev.canary.backend.persistence.entity.TenantEntity;
import dev.canary.backend.persistence.entity.UserEntity;
import dev.canary.backend.persistence.jpa.TenantJpaRepository;
import dev.canary.backend.persistence.jpa.UserJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Signup and login.
 *
 * Signup creates a new tenant AND the first (admin) user for it in one step —
 * the common B2B "start a new workspace" flow. Inviting additional users into an
 * existing tenant is a later addition.
 *
 * Postgres-only: requires the user/tenant tables. The in-memory local profile is
 * an auth-free demo mode.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserJpaRepository users;
    private final TenantJpaRepository tenants;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final dev.canary.backend.billing.SubscriptionService subscriptions;

    public AuthService(
        UserJpaRepository users,
        TenantJpaRepository tenants,
        PasswordEncoder encoder,
        JwtService jwt,
        dev.canary.backend.billing.SubscriptionService subscriptions
    ) {
        this.users = users;
        this.tenants = tenants;
        this.encoder = encoder;
        this.jwt = jwt;
        this.subscriptions = subscriptions;
    }

    @Transactional
    public AuthResult signup(String email, String password, String orgName) {
        String normalizedEmail = normalize(email);
        validateEmail(normalizedEmail);
        validatePassword(password);
        if (orgName == null || orgName.isBlank()) {
            throw new BadRequestException("Organization name is required.");
        }
        if (users.existsByEmail(normalizedEmail)) {
            throw new BadRequestException("An account with that email already exists.");
        }

        // New tenant for this signup.
        String tenantId = "t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        tenants.save(new TenantEntity(tenantId, orgName.trim(), Instant.now(), true));

        UserEntity user = UserEntity.builder()
            .userId("u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16))
            .email(normalizedEmail)
            .passwordHash(encoder.encode(password))
            .tenantId(tenantId)
            .displayName(normalizedEmail.split("@")[0])
            .role("ADMIN")
            .createdAt(Instant.now())
            .active(true)
            .build();
        users.save(user);

        // Every new tenant starts on the Free plan.
        subscriptions.initFree(tenantId);

        log.info("New signup: tenant={} user={}", tenantId, user.getUserId());
        String token = jwt.issue(user.getUserId(), tenantId, user.getRole());
        return new AuthResult(user.getUserId(), token, jwt.ttlSeconds(), user.getEmail(), tenantId, user.getRole());
    }

    @Transactional(readOnly = true)
    public AuthResult login(String email, String password) {
        String normalizedEmail = normalize(email);
        UserEntity user = users.findByEmail(normalizedEmail)
            // Same generic message whether the email is unknown or the password is
            // wrong — don't reveal which accounts exist.
            .filter(u -> u.isActive())
            .orElseThrow(() -> new BadRequestException("Invalid email or password."));

        if (!encoder.matches(password, user.getPasswordHash())) {
            throw new BadRequestException("Invalid email or password.");
        }

        String token = jwt.issue(user.getUserId(), user.getTenantId(), user.getRole());
        return new AuthResult(user.getUserId(), token, jwt.ttlSeconds(), user.getEmail(), user.getTenantId(), user.getRole());
    }

    private String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Issue a fresh access token for an already-authenticated user (used by the
     * refresh-token flow). Looks up the current role so a role change takes effect
     * on refresh.
     */
    @Transactional(readOnly = true)
    public String issueAccessToken(String userId, String tenantId) {
        UserEntity user = users.findById(userId)
            .filter(UserEntity::isActive)
            .orElseThrow(() -> new BadRequestException("Account not found or inactive."));
        return jwt.issue(user.getUserId(), user.getTenantId(), user.getRole());
    }

    private void validateEmail(String email) {
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new BadRequestException("Enter a valid email address.");
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new BadRequestException("Password must be at least 8 characters.");
        }
    }

    /** Result of a successful auth, returned to the controller. */
    public record AuthResult(String userId, String token, long expiresInSeconds, String email,
                             String tenantId, String role) {}
}
