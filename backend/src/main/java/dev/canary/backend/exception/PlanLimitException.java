package dev.canary.backend.exception;

/**
 * Thrown when an action would exceed the tenant's plan limits (e.g. connecting
 * a 5th integration on a plan that allows 4). Maps to HTTP 402 Payment Required,
 * which the frontend uses to prompt an upgrade.
 *
 * @author Saamarth Attray
 */
public class PlanLimitException extends RuntimeException {
    public PlanLimitException(String message) {
        super(message);
    }
}
