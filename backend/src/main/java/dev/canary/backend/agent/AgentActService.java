package dev.canary.backend.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.canary.backend.repository.TenantSecretRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Executes agent actions against PagerDuty, Slack, GitHub, and Jira.
 * Credentials come from TenantSecretRepository (same store as AlertDispatcher).
 * Every execution — success or failure — is written to the audit log.
 * @author Saamarth Attray
 */
@Slf4j
@Service
@Profile("postgres")
@RequiredArgsConstructor
public class AgentActService {

    private static final int    CONNECT_TIMEOUT = 5_000;
    private static final int    READ_TIMEOUT    = 15_000;
    private static final ObjectMapper MAPPER    = new ObjectMapper();

    private final TenantSecretRepository secrets;
    private final AgentApiKeyService     agentApiKeyService;

    @Value("${canary.github.token:}")
    private String globalGithubToken;

    public ActTypes.ActResponse execute(String tenantId, AgentApiKeyEntity keyEntity, ActTypes.ActRequest request) {
        Instant executedAt = Instant.now();
        String  payload    = serialize(request);
        try {
            ActTypes.ActResponse result = dispatch(tenantId, request, executedAt);
            agentApiKeyService.recordAction(tenantId, keyEntity, request.actionType(), request.serviceId(), payload,
                result.success() ? AgentActionAuditEntity.Outcome.SUCCESS : AgentActionAuditEntity.Outcome.FAILED,
                result.success() ? null : result.detail());
            return result;
        } catch (Exception e) {
            log.error("Unexpected failure action={} tenant={}: {}", request.actionType(), tenantId, e.getMessage(), e);
            agentApiKeyService.recordAction(tenantId, keyEntity, request.actionType(), request.serviceId(),
                payload, AgentActionAuditEntity.Outcome.FAILED, e.getMessage());
            return new ActTypes.ActResponse(request.actionType(), request.serviceId(), false, "FAILED",
                "Internal error: " + e.getMessage(), null, executedAt, null);
        }
    }

    private ActTypes.ActResponse dispatch(String tenantId, ActTypes.ActRequest req, Instant executedAt) {
        return switch (req.actionType()) {
            case ActTypes.PAGE_ONCALL      -> pageOncall(tenantId, req, executedAt);
            case ActTypes.DEFER_INCIDENT   -> deferIncident(tenantId, req, executedAt);
            case ActTypes.REASSIGN_PR      -> reassignPr(tenantId, req, executedAt);
            case ActTypes.OPEN_JIRA_TICKET -> openJiraTicket(tenantId, req, executedAt);
            case ActTypes.POST_SLACK_ALERT -> postSlackAlert(tenantId, req, executedAt);
            default -> fail(req, executedAt, "Unknown action type: " + req.actionType());
        };
    }

    // ── PAGE_ONCALL ──────────────────────────────────────────────────────────
    private ActTypes.ActResponse pageOncall(String tenantId, ActTypes.ActRequest req, Instant at) {
        try {
            // TenantSecretRepository uses pagerDutySecret for the routing key
            String routingKey = secrets.pagerDutySecret(tenantId).orElse(null);
            if (routingKey == null || routingKey.isBlank()) return fail(req, at, "PagerDuty routing key not configured.");
            String urgency = req.params().getOrDefault("urgency", "high");
            String message = req.params().getOrDefault("message", "Canary agent alert: " + req.serviceId());
            Map<String, Object> body = Map.of(
                "routing_key", routingKey, "event_action", "trigger",
                "payload", Map.of("summary", message, "severity", urgency.equals("high") ? "critical" : "warning",
                    "source", "canary-agent",
                    "custom_details", Map.of("service", req.serviceId(), "reason", req.reason() != null ? req.reason() : ""))
            );
            String resp   = post("https://events.pagerduty.com/v2/enqueue", "Bearer " + routingKey, body);
            String dedupKey = extractField(resp, "dedup_key");
            log.info("PD page: tenant={} service={} dedup={}", tenantId, req.serviceId(), dedupKey);
            return ok(req, at, "PagerDuty incident triggered. Dedup: " + dedupKey, dedupKey);
        } catch (Exception e) { return fail(req, at, "PagerDuty error: " + e.getMessage()); }
    }

    // ── DEFER_INCIDENT ───────────────────────────────────────────────────────
    private ActTypes.ActResponse deferIncident(String tenantId, ActTypes.ActRequest req, Instant at) {
        try {
            String apiKey     = secrets.pagerDutySecret(tenantId).orElse(null);
            String incidentId = req.params().get("incidentId");
            if (apiKey == null || apiKey.isBlank()) return fail(req, at, "PagerDuty key not configured.");
            if (incidentId == null || incidentId.isBlank()) return fail(req, at, "params.incidentId required.");
            Map<String, Object> body = Map.of("incident", Map.of("type", "incident_reference", "status", "acknowledged"));
            put("https://api.pagerduty.com/incidents/" + incidentId, "Token token=" + apiKey, body);
            log.info("PD defer: tenant={} incident={}", tenantId, incidentId);
            return ok(req, at, "Incident " + incidentId + " acknowledged.", incidentId);
        } catch (Exception e) { return fail(req, at, "PagerDuty defer error: " + e.getMessage()); }
    }

    // ── REASSIGN_PR ──────────────────────────────────────────────────────────
    private ActTypes.ActResponse reassignPr(String tenantId, ActTypes.ActRequest req, Instant at) {
        try {
            String token    = secrets.githubSecret(tenantId).orElse(globalGithubToken);
            String repo     = req.params().get("repo");
            String prNumber = req.params().get("prNumber");
            String reviewer = req.params().get("reviewer");
            if (token == null || token.isBlank()) return fail(req, at, "GitHub token not configured.");
            if (repo == null || prNumber == null || reviewer == null) return fail(req, at, "repo, prNumber, reviewer required.");
            Map<String, Object> body = Map.of("reviewers", List.of(reviewer));
            post("https://api.github.com/repos/" + repo + "/pulls/" + prNumber + "/requested_reviewers", "Bearer " + token, body);
            log.info("GitHub PR reviewer added: tenant={} repo={} pr={} reviewer={}", tenantId, repo, prNumber, reviewer);
            return ok(req, at, "Reviewer @" + reviewer + " added to PR #" + prNumber + " in " + repo + ".", repo + "#" + prNumber);
        } catch (Exception e) { return fail(req, at, "GitHub error: " + e.getMessage()); }
    }

    // ── OPEN_JIRA_TICKET ─────────────────────────────────────────────────────
    private ActTypes.ActResponse openJiraTicket(String tenantId, ActTypes.ActRequest req, Instant at) {
        try {
            String jiraToken = secrets.jiraSecret(tenantId).orElse(null);
            if (jiraToken == null || jiraToken.isBlank()) return fail(req, at, "Jira credentials not configured.");
            // jiraToken format expected: "email:token:jiraUrl"
            String[] parts = jiraToken.split(":", 3);
            if (parts.length < 3) return fail(req, at, "Jira secret format must be email:token:url");
            String email = parts[0], apiToken = parts[1], jiraUrl = parts[2];
            String projectKey  = req.params().getOrDefault("projectKey", "ENG");
            String summary     = req.params().getOrDefault("summary", "Canary risk alert: " + req.serviceId());
            String description = req.params().getOrDefault("description", "Automatically created by Canary agent. Service: " + req.serviceId());
            String priority    = req.params().getOrDefault("priority", "High");
            Map<String, Object> body = Map.of("fields", Map.of(
                "project", Map.of("key", projectKey), "summary", summary,
                "description", Map.of("type", "doc", "version", 1,
                    "content", List.of(Map.of("type", "paragraph", "content",
                        List.of(Map.of("type", "text", "text", description))))),
                "issuetype", Map.of("name", "Task"), "priority", Map.of("name", priority)
            ));
            String auth = "Basic " + Base64.getEncoder().encodeToString((email + ":" + apiToken).getBytes(StandardCharsets.UTF_8));
            String resp = postWithAuth(jiraUrl.replaceAll("/$","") + "/rest/api/3/issue", auth, body);
            String issueKey = extractField(resp, "key");
            log.info("Jira ticket: tenant={} key={}", tenantId, issueKey);
            return ok(req, at, "Jira ticket created: " + issueKey, issueKey);
        } catch (Exception e) { return fail(req, at, "Jira error: " + e.getMessage()); }
    }

    // ── POST_SLACK_ALERT ─────────────────────────────────────────────────────
    private ActTypes.ActResponse postSlackAlert(String tenantId, ActTypes.ActRequest req, Instant at) {
        try {
            String webhookUrl = secrets.slackSecret(tenantId).orElse(null);
            if (webhookUrl == null || webhookUrl.isBlank()) return fail(req, at, "Slack webhook not configured.");
            String message = req.params().getOrDefault("message", "Canary agent alert for service: " + req.serviceId());
            String urgency = req.params().getOrDefault("urgency", "warning");
            String emoji   = switch (urgency) { case "critical" -> ":red_circle:"; case "info" -> ":large_blue_circle:"; default -> ":large_yellow_circle:"; };
            Map<String, Object> body = Map.of("blocks", List.of(
                Map.of("type", "section", "text", Map.of("type", "mrkdwn",
                    "text", emoji + " *Canary Agent Alert* — `" + req.serviceId() + "`\n" + message)),
                Map.of("type", "context", "elements", List.of(Map.of("type", "mrkdwn",
                    "text", "Triggered automatically by Canary agent" + (req.reason() != null ? " | " + req.reason() : ""))))
            ));
            post(webhookUrl, null, body);
            log.info("Slack alert: tenant={} service={}", tenantId, req.serviceId());
            return ok(req, at, "Slack alert posted.", null);
        } catch (Exception e) { return fail(req, at, "Slack error: " + e.getMessage()); }
    }

    // ── HTTP helpers ─────────────────────────────────────────────────────────
    private String post(String url, String auth, Map<String, Object> body) throws IOException {
        return postWithAuth(url, auth, body);
    }

    private String postWithAuth(String url, String auth, Map<String, Object> body) throws IOException {
        HttpURLConnection c = open(url, "POST");
        if (auth != null) c.setRequestProperty("Authorization", auth);
        write(c, body);
        return read(c);
    }

    private void put(String url, String auth, Map<String, Object> body) throws IOException {
        HttpURLConnection c = open(url, "PUT");
        if (auth != null) c.setRequestProperty("Authorization", auth);
        write(c, body);
        read(c);
    }

    private HttpURLConnection open(String url, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(CONNECT_TIMEOUT);
        c.setReadTimeout(READ_TIMEOUT);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        return c;
    }

    private void write(HttpURLConnection c, Map<String, Object> body) throws IOException {
        try (OutputStream os = c.getOutputStream()) { os.write(MAPPER.writeValueAsBytes(body)); }
    }

    private String read(HttpURLConnection c) throws IOException {
        int status = c.getResponseCode();
        var stream = status >= 400 ? c.getErrorStream() : c.getInputStream();
        if (stream == null) return "";
        String body = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        if (status >= 400) throw new IOException("HTTP " + status + ": " + body);
        return body;
    }

    private String extractField(String json, String field) {
        try { return MAPPER.readTree(json).path(field).asText(""); } catch (Exception e) { return ""; }
    }

    private ActTypes.ActResponse ok(ActTypes.ActRequest req, Instant at, String detail, String ref) {
        return new ActTypes.ActResponse(req.actionType(), req.serviceId(), true, "SUCCESS", detail, ref, at, null);
    }

    private ActTypes.ActResponse fail(ActTypes.ActRequest req, Instant at, String detail) {
        return new ActTypes.ActResponse(req.actionType(), req.serviceId(), false, "FAILED", detail, null, at, null);
    }

    private String serialize(ActTypes.ActRequest req) {
        try { return MAPPER.writeValueAsString(req); } catch (Exception e) { return "{}"; }
    }
}
