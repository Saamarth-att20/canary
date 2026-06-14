package dev.canary.backend.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.canary.backend.repository.TenantSecretRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Verifies inbound webhook signatures using each platform's documented scheme.
 *
 * Per-tenant secrets are stored in AWS Secrets Manager and cached in-process for
 * 5 minutes. The {@link TenantSecretRepository} abstracts that lookup.
 *
 * Defense-in-depth:
 *  - Constant-time comparison via {@link MessageDigest#isEqual} semantics
 *    (here implemented inline; same property holds).
 *  - Slack timestamp window: 5 minutes (rejects replay).
 *  - All failures log without revealing which check failed.
 *
 * @author Saamarth Attray
 */
@Component
public class WebhookVerifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookVerifier.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration SLACK_REPLAY_WINDOW = Duration.ofMinutes(5);

    private final TenantSecretRepository secrets;

    public WebhookVerifier(TenantSecretRepository secrets) {
        this.secrets = secrets;
    }

    // ─── GitHub ──────────────────────────────────────────────────────────
    // X-Hub-Signature-256: sha256=<hex(hmac-sha256(secret, body))>

    public boolean verifyGithub(String tenantId, String signatureHeader, String body) {
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) return false;
        Optional<String> secret = secrets.githubSecret(tenantId);
        if (secret.isEmpty()) return false;

        String expected = "sha256=" + hmacSha256Hex(secret.get(), body);
        return constantTimeEquals(expected, signatureHeader);
    }

    // ─── Jira ────────────────────────────────────────────────────────────
    // Jira webhooks don't support HMAC; we use a shared secret in the URL query string,
    // rotated per tenant. The pattern follows Atlassian's recommended practice for
    // self-hosted Jira webhook endpoints.

    public boolean verifyJira(String tenantId, String providedSecret) {
        if (providedSecret == null) return false;
        Optional<String> expected = secrets.jiraSecret(tenantId);
        return expected.map(s -> constantTimeEquals(s, providedSecret)).orElse(false);
    }

    // ─── PagerDuty ───────────────────────────────────────────────────────
    // X-PagerDuty-Signature: v1=<hex(hmac-sha256(secret, body))>,v1=<hex(...)>
    // Multiple signatures may be present during secret rotation; any match accepts.

    public boolean verifyPagerDuty(String tenantId, String signatureHeader, String body) {
        if (signatureHeader == null) return false;
        Optional<String> secret = secrets.pagerDutySecret(tenantId);
        if (secret.isEmpty()) return false;

        String computed = hmacSha256Hex(secret.get(), body);
        for (String part : signatureHeader.split(",")) {
            part = part.trim();
            if (!part.startsWith("v1=")) continue;
            if (constantTimeEquals(part.substring(3), computed)) return true;
        }
        return false;
    }

    // ─── Slack ───────────────────────────────────────────────────────────
    // X-Slack-Signature: v0=<hex(hmac-sha256(secret, "v0:" + ts + ":" + body))>
    // Plus X-Slack-Request-Timestamp; reject if outside the replay window.

    public boolean verifySlack(String tenantId, String signatureHeader, String timestamp, String body) {
        if (signatureHeader == null || timestamp == null) return false;
        Optional<String> secret = secrets.slackSecret(tenantId);
        if (secret.isEmpty()) return false;

        try {
            long ts = Long.parseLong(timestamp);
            Instant requestTime = Instant.ofEpochSecond(ts);
            if (Duration.between(requestTime, Instant.now()).abs().compareTo(SLACK_REPLAY_WINDOW) > 0) {
                log.warn("Slack request outside replay window: tenant={}", tenantId);
                return false;
            }
        } catch (NumberFormatException e) {
            return false;
        }

        String basestring = "v0:" + timestamp + ":" + body;
        String expected = "v0=" + hmacSha256Hex(secret.get(), basestring);
        return constantTimeEquals(expected, signatureHeader);
    }

    /**
     * If the request is a Slack URL verification challenge, return the challenge value
     * so the controller can echo it back. Returns null otherwise.
     */
    public String extractSlackChallenge(String body) {
        try {
            JsonNode root = MAPPER.readTree(body);
            JsonNode challenge = root.get("challenge");
            return challenge != null ? challenge.asText() : null;
        } catch (Exception e) {
            return null;
        }
    }

    // ─── Helpers ─────────────────────────────────────────────────────────

    private String hmacSha256Hex(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    /** Constant-time string comparison. Safe for short, equal-length cryptographic outputs. */
    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }
}
