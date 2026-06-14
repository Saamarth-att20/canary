package dev.canary.backend.exception;

/**
 * Thrown when a request attempts to access another tenant's data. Maps to HTTP 403.
 *
 * @author Saamarth Attray
 */
public class TenantAccessException extends RuntimeException {
    public TenantAccessException(String message) {
        super(message);
    }
}
