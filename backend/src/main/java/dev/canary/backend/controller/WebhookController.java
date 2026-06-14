package dev.canary.backend.controller;

import dev.canary.backend.exception.WebhookValidationException;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.security.WebhookVerifier;
import dev.canary.backend.service.IngestionService;
import dev.canary.backend.service.TenantDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Inbound webhooks from third-party integrations. One endpoint per source.
 *
 * Each endpoint:
 *  1. Verifies the platform-specific signature (HMAC) against the raw body.
 *  2. Hands the payload to the {@link IngestionService} for parsing + storage.
 *  3. Returns 202 Accepted immediately. Heavy processing is async.
 *
 * Slack's URL verification challenge is handled inline because the platform
 * requires a synchronous {@code challenge} response.
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final WebhookVerifier verifier;
    private final IngestionService ingestion;
    private final TenantDirectory tenants;

    public WebhookController(WebhookVerifier verifier, IngestionService ingestion, TenantDirectory tenants) {
        this.verifier = verifier;
        this.ingestion = ingestion;
        this.tenants = tenants;
    }

    @PostMapping(value = "/github", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> github(
        @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
        @RequestHeader(value = "X-GitHub-Event", required = false) String eventType,
        @RequestParam("tenantId") String tenantId,
        @RequestBody String body
    ) {
        if (!verifier.verifyGithub(tenantId, signature, body)) {
            throw new WebhookValidationException("Invalid GitHub signature");
        }
        tenants.register(tenantId);
        log.info("GitHub webhook received: tenant={} event={}", tenantId, eventType);
        ingestion.ingestAsync(tenantId, SignalSource.GITHUB, body);
        return ResponseEntity.accepted().body(Map.of("status", "accepted"));
    }

    @PostMapping(value = "/jira", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> jira(
        @RequestHeader(value = "X-Atlassian-Webhook-Identifier", required = false) String requestId,
        @RequestParam("tenantId") String tenantId,
        @RequestParam(value = "secret", required = false) String secret,
        @RequestBody String body
    ) {
        if (!verifier.verifyJira(tenantId, secret)) {
            throw new WebhookValidationException("Invalid Jira secret");
        }
        tenants.register(tenantId);
        log.info("Jira webhook received: tenant={} requestId={}", tenantId, requestId);
        ingestion.ingestAsync(tenantId, SignalSource.JIRA, body);
        return ResponseEntity.accepted().body(Map.of("status", "accepted"));
    }

    @PostMapping(value = "/pagerduty", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> pagerduty(
        @RequestHeader(value = "X-PagerDuty-Signature", required = false) String signature,
        @RequestParam("tenantId") String tenantId,
        @RequestBody String body
    ) {
        if (!verifier.verifyPagerDuty(tenantId, signature, body)) {
            throw new WebhookValidationException("Invalid PagerDuty signature");
        }
        tenants.register(tenantId);
        log.info("PagerDuty webhook received: tenant={}", tenantId);
        ingestion.ingestAsync(tenantId, SignalSource.PAGERDUTY, body);
        return ResponseEntity.accepted().body(Map.of("status", "accepted"));
    }

    @PostMapping(value = "/slack", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> slack(
        @RequestHeader(value = "X-Slack-Signature", required = false) String signature,
        @RequestHeader(value = "X-Slack-Request-Timestamp", required = false) String timestamp,
        @RequestParam("tenantId") String tenantId,
        @RequestBody String body
    ) {
        // Slack URL verification — must respond synchronously with the challenge value.
        String challenge = verifier.extractSlackChallenge(body);
        if (challenge != null) {
            return ResponseEntity.ok(Map.of("challenge", challenge));
        }

        if (!verifier.verifySlack(tenantId, signature, timestamp, body)) {
            throw new WebhookValidationException("Invalid Slack signature");
        }
        tenants.register(tenantId);
        log.info("Slack webhook received: tenant={}", tenantId);
        ingestion.ingestAsync(tenantId, SignalSource.SLACK, body);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("status", "accepted"));
    }
}
