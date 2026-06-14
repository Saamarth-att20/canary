package dev.canary.backend.exception;

/**
 * Thrown when a requested resource does not exist for the calling tenant.
 * Maps to HTTP 404.
 *
 * @author Saamarth Attray
 */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
