package dev.canary.backend.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Centralized exception handling. Every error response shares one shape so the
 * frontend doesn't need source-specific branching.
 *
 * Response shape:
 * <pre>
 * {
 *   "errorId":   "uuid",
 *   "timestamp": "2026-05-25T18:42:10Z",
 *   "status":    401,
 *   "code":      "WEBHOOK_INVALID_SIGNATURE",
 *   "message":   "human-safe explanation"
 * }
 * </pre>
 *
 * Webhook signature failures intentionally do NOT echo which check failed —
 * that's a side-channel attackers can use to tune their forgery attempts.
 *
 * @author Saamarth Attray
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(WebhookValidationException.class)
    public ResponseEntity<Map<String, Object>> handleWebhookValidation(WebhookValidationException e) {
        String errorId = newErrorId();
        // Log with detail server-side; do NOT leak detail to the caller.
        log.warn("Webhook validation failed [{}]: {}", errorId, e.getMessage());
        return error(errorId, HttpStatus.UNAUTHORIZED, "WEBHOOK_INVALID_SIGNATURE",
            "Webhook signature verification failed.");
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException e) {
        return error(newErrorId(), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler(TenantAccessException.class)
    public ResponseEntity<Map<String, Object>> handleTenantAccess(TenantAccessException e) {
        String errorId = newErrorId();
        log.warn("Tenant access violation [{}]: {}", errorId, e.getMessage());
        return error(errorId, HttpStatus.FORBIDDEN, "TENANT_ACCESS_DENIED",
            "Access denied for the requested resource.");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, Object>> handleMissingHeader(MissingRequestHeaderException e) {
        return error(newErrorId(), HttpStatus.BAD_REQUEST, "MISSING_HEADER",
            "Required header missing: " + e.getHeaderName());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
            .map(f -> f.getField() + ": " + f.getDefaultMessage())
            .reduce((a, b) -> a + "; " + b)
            .orElse("validation failed");
        return error(newErrorId(), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", detail);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException e) {
        return error(newErrorId(), HttpStatus.BAD_REQUEST, "MALFORMED_BODY",
            "Request body could not be parsed.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException e) {
        return error(newErrorId(), HttpStatus.BAD_REQUEST, "BAD_REQUEST", e.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<Map<String, Object>> handleBadRequest(BadRequestException e) {
        return error(newErrorId(), HttpStatus.BAD_REQUEST, "BAD_REQUEST", e.getMessage());
    }

    @ExceptionHandler(PlanLimitException.class)
    public ResponseEntity<Map<String, Object>> handlePlanLimit(PlanLimitException e) {
        // 402 Payment Required — the frontend uses this to prompt an upgrade.
        return error(newErrorId(), HttpStatus.PAYMENT_REQUIRED, "PLAN_LIMIT", e.getMessage());
    }

    /** Catch-all. Always logs full stack trace; returns a generic 500 with an errorId for support. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception e) {
        String errorId = newErrorId();
        log.error("Unexpected error [{}]", errorId, e);
        return error(errorId, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
            "An unexpected error occurred. Reference: " + errorId);
    }

    private ResponseEntity<Map<String, Object>> error(
        String errorId, HttpStatus status, String code, String message
    ) {
        Map<String, Object> body = new HashMap<>();
        body.put("errorId", errorId);
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("code", code);
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }

    private String newErrorId() {
        return UUID.randomUUID().toString();
    }
}
