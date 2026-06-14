package dev.canary.backend.exception;

/**
 * Thrown for client-side input errors (validation, duplicate signup, bad
 * credentials). Maps to HTTP 400.
 *
 * @author Saamarth Attray
 */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
