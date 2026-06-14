package dev.canary.backend.exception;

/**
 * Thrown when a webhook payload fails signature verification or schema validation.
 * Maps to HTTP 401 in {@link GlobalExceptionHandler} — we don't reveal which check failed.
 *
 * @author Saamarth Attray
 */
public class WebhookValidationException extends RuntimeException {
    public WebhookValidationException(String message) {
        super(message);
    }
}
