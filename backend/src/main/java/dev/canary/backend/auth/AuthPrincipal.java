package dev.canary.backend.auth;

/**
 * The verified identity extracted from a JWT. Carried through the security context
 * and used to scope every data access to {@link #tenantId()}.
 *
 * @author Saamarth Attray
 */
public record AuthPrincipal(String userId, String tenantId, String role) {
}
