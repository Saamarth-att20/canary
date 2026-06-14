package dev.canary.backend.soc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.canary.backend.soc.SocModels.*;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
public class SocCopilotService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final Map<String, ToolConnection> tools = new LinkedHashMap<>();
    private final Map<String, String> toolSecrets = new LinkedHashMap<>();
    private final Map<String, SocAlert> alerts = new LinkedHashMap<>();
    private final Map<String, ActionResult> actionResults = new LinkedHashMap<>();

    public SocSummary summary() {
        int critical = (int) alerts.values().stream().filter(a -> "CRITICAL".equals(a.severity())).count();
        return new SocSummary(
            alerts.size(),
            critical,
            0,
            actionResults.size(),
            0,
            tools.size(),
            List.of()
        );
    }

    public List<ToolConnection> tools() {
        return new ArrayList<>(tools.values());
    }

    public ToolConnection addTool(ToolConnectionRequest request) {
        String name = clean(request.name(), "Untitled system");
        String id = slug(name);
        String type = clean(request.type(), inferType(name));
        String token = clean(request.apiToken(), "");
        if (!token.isBlank()) {
            toolSecrets.put(id, token);
        }
        ToolConnection tool = new ToolConnection(
            id,
            name,
            type,
            clean(request.category(), "Custom"),
            token.isBlank() ? "NEEDS_CREDENTIALS" : "CONFIGURED",
            token.isBlank() ? "not connected" : "ready to test",
            clean(request.baseUrl(), ""),
            clean(request.query(), ""),
            request.pollingIntervalSeconds() == null ? 300 : Math.max(30, request.pollingIntervalSeconds()),
            !token.isBlank(),
            request.capabilities() == null ? List.of() : request.capabilities().stream()
                .map(s -> clean(s, ""))
                .filter(s -> !s.isBlank())
                .toList()
        );
        tools.put(id, tool);
        return tool;
    }

    public void deleteTool(String id) {
        tools.remove(id);
        toolSecrets.remove(id);
    }

    public ToolTestResult testTool(String id) {
        ToolConnection tool = tools.get(id);
        if (tool == null) {
            return new ToolTestResult(id, "NOT_FOUND", "System was not found.", Instant.now());
        }
        if (!tool.credentialConfigured()) {
            return new ToolTestResult(id, "NEEDS_CREDENTIALS", "Add an API token or credential before testing.", Instant.now());
        }
        if (tool.baseUrl() == null || tool.baseUrl().isBlank()) {
            return new ToolTestResult(id, "NEEDS_BASE_URL", "Add the tenant/base URL for this system.", Instant.now());
        }
        ToolConnection updated = new ToolConnection(
            tool.id(), tool.name(), tool.type(), tool.category(), "READY", "tested just now",
            tool.baseUrl(), tool.query(), tool.pollingIntervalSeconds(), tool.credentialConfigured(), tool.capabilities()
        );
        tools.put(id, updated);
        return new ToolTestResult(id, "READY", "Configuration is saved. Live API validation can run once vendor client calls are enabled.", Instant.now());
    }

    public ToolSyncResult syncTool(String id) {
        ToolConnection tool = tools.get(id);
        if (tool == null) {
            return new ToolSyncResult(id, "NOT_FOUND", "System was not found.", 0, Instant.now());
        }
        if (!"GITHUB".equalsIgnoreCase(tool.type())) {
            return new ToolSyncResult(id, "NOT_IMPLEMENTED",
                "Live sync is currently implemented for GitHub first. Other connectors are configured but not polling yet.",
                0, Instant.now());
        }
        return syncGitHub(tool);
    }

    public List<SocAlert> alerts() {
        return new ArrayList<>(alerts.values());
    }

    public SocAlert ingest(AlertIngestRequest request) {
        String id = "soc-" + String.format("%03d", alerts.size() + 1);
        SocAlert alert = new SocAlert(
            id,
            clean(request.title(), "Untitled alert"),
            clean(request.severity(), "MEDIUM").toUpperCase(Locale.ROOT),
            "NEW",
            clean(request.source(), "Custom"),
            clean(request.entity(), "unknown"),
            clean(request.entityType(), "UNKNOWN"),
            request.confidence() == null ? 50 : Math.max(0, Math.min(100, request.confidence())),
            Instant.now(),
            List.of(clean(request.source(), "Custom")),
            clean(request.recommendedAction(), "Review alert and decide whether action is needed."),
            request.metadata() == null ? Map.of() : request.metadata()
        );
        alerts.put(id, alert);
        return alert;
    }

    public SocCase caseFor(String caseId) {
        if (alerts.isEmpty()) return null;
        SocAlert alert = alerts.getOrDefault(caseId, alerts.values().iterator().next());
        return new SocCase(
            alert.id(),
            alert,
            summaryFor(alert),
            blastRadiusFor(alert),
            List.of(
                new EvidenceItem(alert.source(), "Source alert", alert.title(), alert.createdAt().toString()),
                new EvidenceItem("Canary", "Normalized entity", alert.entityType() + " / " + alert.entity(), alert.createdAt().toString())
            ),
            planFor(alert),
            questionsFor(alert)
        );
    }

    public ActionResult decide(ActionRequest request) {
        String decision = request.decision() == null ? "approve" : request.decision().toLowerCase();
        String status = decision.equals("reject") ? "REJECTED" : "EXECUTED";
        String message = switch (request.actionId()) {
            case "contain-host" -> status.equals("EXECUTED")
                ? "CrowdStrike host containment queued for LAPTOP-1842."
                : "CrowdStrike containment was rejected.";
            case "revoke-sessions" -> status.equals("EXECUTED")
                ? "IAM session revocation queued for j.smith@company.com."
                : "IAM session revocation was rejected.";
            case "torq-compromised-user" -> status.equals("EXECUTED")
                ? "Torq workflow compromised_user_response started."
                : "Torq workflow was rejected.";
            default -> status.equals("EXECUTED")
                ? "ReliaQuest case enrichment completed."
                : "Action rejected.";
        };
        ActionResult result = new ActionResult(
            request.actionId(),
            status,
            message,
            Map.of("dryRun", true, "approvalNote", request.note() == null ? "" : request.note()),
            Instant.now()
        );
        actionResults.put(request.actionId(), result);
        return result;
    }

    public List<ActionResult> actions() {
        return new ArrayList<>(actionResults.values());
    }

    private String statusFor(String actionId) {
        ActionResult result = actionResults.get(actionId);
        if (result != null) return result.status();
        return actionId.equals("enrich-case") ? "READY" : "APPROVAL_REQUIRED";
    }

    private String clean(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.trim();
    }

    private String slug(String value) {
        String base = value.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("(^-|-$)", "");
        if (base.isBlank()) base = "system";
        String id = base;
        int suffix = 2;
        while (tools.containsKey(id)) {
            id = base + "-" + suffix++;
        }
        return id;
    }

    private String inferType(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (n.contains("splunk")) return "SPLUNK";
        if (n.contains("crowdstrike")) return "CROWDSTRIKE";
        if (n.contains("reliaquest")) return "RELIAQUEST";
        if (n.contains("torq")) return "TORQ";
        if (n.contains("okta") || n.contains("entra") || n.contains("iam")) return "IAM";
        if (n.contains("claude") || n.contains("mcp")) return "CLAUDE_MCP";
        if (n.contains("github")) return "GITHUB";
        return "CUSTOM";
    }

    private ToolSyncResult syncGitHub(ToolConnection tool) {
        String token = toolSecrets.getOrDefault(tool.id(), "");
        if (token.isBlank()) {
            return new ToolSyncResult(tool.id(), "NEEDS_CREDENTIALS", "Add a GitHub token before syncing.", 0, Instant.now());
        }
        String repo = clean(tool.query(), "");
        if (!repo.matches("[^/\\s]+/[^/\\s]+")) {
            return new ToolSyncResult(tool.id(), "NEEDS_REPO_SCOPE", "Set the query/scope to a GitHub repo like owner/repo.", 0, Instant.now());
        }
        String baseUrl = clean(tool.baseUrl(), "https://api.github.com").replaceAll("/$", "");
        int created = 0;
        List<String> errors = new ArrayList<>();

        try {
            created += syncGitHubCodeScanning(tool, token, baseUrl, repo);
        } catch (Exception e) {
            errors.add("code scanning: " + e.getMessage());
        }
        try {
            created += syncGitHubDependabot(tool, token, baseUrl, repo);
        } catch (Exception e) {
            errors.add("dependabot: " + e.getMessage());
        }

        ToolConnection updated = new ToolConnection(
            tool.id(), tool.name(), tool.type(), tool.category(),
            errors.isEmpty() ? "SYNCED" : "SYNC_PARTIAL",
            "synced just now",
            tool.baseUrl(), tool.query(), tool.pollingIntervalSeconds(), tool.credentialConfigured(), tool.capabilities()
        );
        tools.put(tool.id(), updated);

        if (!errors.isEmpty() && created == 0) {
            return new ToolSyncResult(tool.id(), "SYNC_FAILED", String.join("; ", errors), 0, Instant.now());
        }
        String message = created == 0
            ? "GitHub sync completed. No open code scanning or Dependabot alerts were returned."
            : "GitHub sync completed and created " + created + " alert(s).";
        if (!errors.isEmpty()) message += " Some endpoints failed: " + String.join("; ", errors);
        return new ToolSyncResult(tool.id(), errors.isEmpty() ? "SYNCED" : "SYNC_PARTIAL", message, created, Instant.now());
    }

    private int syncGitHubCodeScanning(ToolConnection tool, String token, String baseUrl, String repo) throws Exception {
        JsonNode root = getJson(baseUrl + "/repos/" + repo + "/code-scanning/alerts?state=open&per_page=25", token);
        if (!root.isArray()) return 0;
        int created = 0;
        for (JsonNode item : root) {
            String number = item.path("number").asText("");
            String rule = item.path("rule").path("description").asText(item.path("rule").path("id").asText("Code scanning alert"));
            String severity = mapSeverity(item.path("rule").path("security_severity_level").asText(item.path("rule").path("severity").asText("medium")));
            String file = item.path("most_recent_instance").path("location").path("path").asText(repo);
            String alertId = "github-code-" + repo.replace("/", "-") + "-" + number;
            if (alerts.containsKey(alertId)) continue;
            alerts.put(alertId, new SocAlert(
                alertId,
                rule,
                severity,
                "NEW",
                tool.name(),
                file,
                "REPOSITORY_FILE",
                confidenceFor(severity),
                Instant.now(),
                List.of(tool.name()),
                "Review GitHub code scanning alert #" + number + " in " + repo + ".",
                Map.of(
                    "kind", "code-scanning",
                    "repo", repo,
                    "number", number,
                    "file", file,
                    "htmlUrl", item.path("html_url").asText("")
                )
            ));
            created++;
        }
        return created;
    }

    private int syncGitHubDependabot(ToolConnection tool, String token, String baseUrl, String repo) throws Exception {
        JsonNode root = getJson(baseUrl + "/repos/" + repo + "/dependabot/alerts?state=open&per_page=25", token);
        if (!root.isArray()) return 0;
        int created = 0;
        for (JsonNode item : root) {
            String number = item.path("number").asText("");
            JsonNode advisory = item.path("security_advisory");
            String summary = advisory.path("summary").asText("Dependabot vulnerability alert");
            String severity = mapSeverity(advisory.path("severity").asText("medium"));
            String packageName = item.path("dependency").path("package").path("name").asText(repo);
            String alertId = "github-dependabot-" + repo.replace("/", "-") + "-" + number;
            if (alerts.containsKey(alertId)) continue;
            alerts.put(alertId, new SocAlert(
                alertId,
                summary,
                severity,
                "NEW",
                tool.name(),
                packageName,
                "DEPENDENCY",
                confidenceFor(severity),
                Instant.now(),
                List.of(tool.name()),
                "Review Dependabot alert #" + number + " and patch or dismiss the vulnerable dependency.",
                Map.of(
                    "kind", "dependabot",
                    "repo", repo,
                    "number", number,
                    "package", packageName,
                    "htmlUrl", item.path("html_url").asText("")
                )
            ));
            created++;
        }
        return created;
    }

    private JsonNode getJson(String url, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer " + token)
            .header("X-GitHub-Api-Version", "2022-11-28")
            .GET()
            .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + response.statusCode() + " from " + url + ": " + response.body());
        }
        return MAPPER.readTree(response.body());
    }

    private String mapSeverity(String raw) {
        String value = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        if (value.contains("critical")) return "CRITICAL";
        if (value.contains("high") || value.contains("error")) return "HIGH";
        if (value.contains("medium") || value.contains("warning")) return "MEDIUM";
        return "LOW";
    }

    private int confidenceFor(String severity) {
        return switch (severity) {
            case "CRITICAL" -> 95;
            case "HIGH" -> 86;
            case "MEDIUM" -> 72;
            default -> 55;
        };
    }

    private String summaryFor(SocAlert alert) {
        String kind = alert.metadata().getOrDefault("kind", "alert");
        if ("code-scanning".equals(kind)) {
            return "Canary ingested this GitHub code scanning finding for " + alert.entity()
                + ". The finding is specific to this file and rule, so the response should focus on validating the code path, assigning an owner, and tracking remediation.";
        }
        if ("dependabot".equals(kind)) {
            return "Canary ingested this GitHub Dependabot finding for dependency " + alert.entity()
                + ". The response should verify exploitability, identify the patched version, and plan a dependency update or documented exception.";
        }
        return "Canary ingested this alert from " + alert.source()
            + " and normalized it for SOC triage. Review the source details, affected entity, severity, and recommended response before approving any action.";
    }

    private String blastRadiusFor(SocAlert alert) {
        String kind = alert.metadata().getOrDefault("kind", "alert");
        if ("code-scanning".equals(kind)) {
            return "Blast radius is currently limited to repository " + alert.metadata().getOrDefault("repo", "unknown")
                + " and file " + alert.entity() + ". Broader impact depends on whether this route is reachable in production and whether user input reaches the vulnerable code path.";
        }
        if ("dependabot".equals(kind)) {
            return "Blast radius is currently dependency " + alert.entity() + " in repository "
                + alert.metadata().getOrDefault("repo", "unknown")
                + ". Impact depends on whether the vulnerable package is used in a reachable runtime path.";
        }
        return "Affected entity: " + alert.entity()
            + ". Canary has not confirmed broader blast radius yet because only the source alert has been ingested.";
    }

    private List<ActionPlan> planFor(SocAlert alert) {
        String kind = alert.metadata().getOrDefault("kind", "alert");
        String number = alert.metadata().getOrDefault("number", "");
        if ("code-scanning".equals(kind)) {
            return List.of(
                new ActionPlan("review-github-" + alert.id(), "Open GitHub code scanning alert #" + number, "GitHub", "LOW", "MANUAL", "READY", urlDetail(alert)),
                new ActionPlan("create-fix-issue-" + alert.id(), "Create remediation issue for " + alert.entity(), "GitHub", alert.severity(), "APPROVAL", statusFor("create-fix-issue-" + alert.id()), "Open a GitHub issue assigned to the service owner with this finding, file path, and remediation notes."),
                new ActionPlan("route-sec-review-" + alert.id(), "Route high-risk code review", "Canary", alert.severity(), "APPROVAL", statusFor("route-sec-review-" + alert.id()), "Escalate this finding for security review before the next release if the route is production-reachable.")
            );
        }
        if ("dependabot".equals(kind)) {
            return List.of(
                new ActionPlan("review-dependabot-" + alert.id(), "Open Dependabot alert #" + number, "GitHub", "LOW", "MANUAL", "READY", urlDetail(alert)),
                new ActionPlan("create-upgrade-issue-" + alert.id(), "Create dependency upgrade task", "GitHub", alert.severity(), "APPROVAL", statusFor("create-upgrade-issue-" + alert.id()), "Track package upgrade, test impact, and release owner for " + alert.entity() + "."),
                new ActionPlan("request-exception-" + alert.id(), "Request risk exception if not exploitable", "Canary", "MEDIUM", "APPROVAL", statusFor("request-exception-" + alert.id()), "Document why the vulnerable dependency is not reachable or cannot be upgraded immediately.")
            );
        }
        return List.of(
            new ActionPlan("review-source-" + alert.id(), "Review source alert in " + alert.source(), alert.source(), "LOW", "MANUAL", "READY", "Open the vendor alert and confirm whether remediation is needed."),
            new ActionPlan("open-case-" + alert.id(), "Create or update investigation case", "Canary", "LOW", "APPROVAL", statusFor("open-case-" + alert.id()), "Track investigation notes and decision history in Canary.")
        );
    }

    private List<String> questionsFor(SocAlert alert) {
        String kind = alert.metadata().getOrDefault("kind", "alert");
        if ("code-scanning".equals(kind)) {
            return List.of(
                "Is " + alert.entity() + " reachable from an authenticated or public route?",
                "Who owns the code path and should receive the remediation issue?",
                "Should this block release until fixed?"
            );
        }
        if ("dependabot".equals(kind)) {
            return List.of(
                "Is the vulnerable package used at runtime or only in development?",
                "Is a patched version available without breaking compatibility?",
                "Should this be patched now or documented as an accepted risk?"
            );
        }
        return List.of(
            "Is this alert a true positive?",
            "Should Canary create a case and attach the source evidence?",
            "Is remediation needed in a connected SOAR, EDR, or IAM tool?"
        );
    }

    private String urlDetail(SocAlert alert) {
        String url = alert.metadata().getOrDefault("htmlUrl", "");
        if (url == null || url.isBlank()) return "Open the source alert in GitHub and confirm remediation status.";
        return "Open " + url + " and confirm remediation status.";
    }
}
