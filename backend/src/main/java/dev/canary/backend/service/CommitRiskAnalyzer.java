package dev.canary.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.canary.backend.model.SignalType;
import dev.canary.backend.persistence.entity.SignalEntity;
import dev.canary.backend.persistence.jpa.SignalJpaRepository;
import dev.canary.backend.repository.TenantSecretRepository;
import dev.canary.backend.scoring.FactorCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Fetches the commits that drove a service's risk score up and asks Claude
 * to explain exactly what's risky and how to fix it.
 *
 * Flow:
 *   1. Query recent GITHUB_COMMIT signals for the service (last 48h).
 *   2. Fetch each commit's diff from GitHub API.
 *   3. Send the diffs + factor context to Claude.
 *   4. Return structured findings: risky file, exact lines, reason, fix.
 *
 * Falls back gracefully if GitHub token is absent or Claude is unavailable.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class CommitRiskAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(CommitRiskAnalyzer.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SignalJpaRepository signals;
    private final String anthropicKey;
    private final String githubToken;
    private final boolean enabled;
    private final String model;

    public CommitRiskAnalyzer(
        SignalJpaRepository signals,
        TenantSecretRepository secrets,
        FactorCatalog catalog,
        @Value("${canary.anthropic.api-key:}") String anthropicKey,
        @Value("${canary.github.token:}") String githubToken,
        @Value("${canary.anthropic.enabled:true}") boolean enabled,
        @Value("${canary.anthropic.model:claude-sonnet-4-6}") String model
    ) {
        this.signals      = signals;
        this.anthropicKey = anthropicKey;
        this.githubToken  = githubToken.isBlank() ? "" : githubToken;
        this.enabled      = enabled;
        this.model        = model;
        log.info("CommitRiskAnalyzer: githubToken={}, anthropicEnabled={}, anthropicKey={}, model={}",
            this.githubToken.isBlank() ? "NOT SET" : "SET (" + this.githubToken.length() + " chars)",
            this.enabled,
            this.anthropicKey.isBlank() ? "NOT SET" : "SET",
            this.model);
    }

    public record CommitFinding(
        String sha,
        String shortSha,
        String author,
        String message,
        String file,
        int    lineNumber,
        String riskReason,
        String suggestedFix,
        String severity        // HIGH / MEDIUM / LOW
    ) {}

    public record AnalysisResult(
        String serviceId,
        List<CommitFinding> findings,
        String summary,
        boolean analysisAvailable
    ) {}

    /**
     * Analyse the last 48h of commits for the given service.
     * Returns an empty result (never throws) so the main detail endpoint is unaffected.
     */
    public AnalysisResult analyse(String tenantId, String serviceId) {
        try {
            return doAnalyse(tenantId, serviceId);
        } catch (Exception e) {
            log.warn("Commit analysis failed for {}/{}: {}", tenantId, serviceId, e.getMessage());
            return new AnalysisResult(serviceId, List.of(),
                "Analysis unavailable — check GitHub token and Anthropic API key configuration.", false);
        }
    }

    private AnalysisResult doAnalyse(String tenantId, String serviceId) {
        // 1. Pull recent commit signals.
        Instant since = Instant.now().minus(48, ChronoUnit.HOURS);
        List<SignalEntity> recent = signals.findByTenantIdAndServiceIdAndTypeAndTimestampAfter(
            tenantId, serviceId, SignalType.GITHUB_COMMIT, since
        );

        if (recent.isEmpty()) {
            return new AnalysisResult(serviceId, List.of(),
                "No commits in the last 48 hours — behavioral score may be driven by on-call load, "
                + "PR churn, or review-depth changes rather than direct code activity.", true);
        }

        // 2. Collect unique SHAs and the repo name.
        String repo = recent.stream()
            .map(s -> s.getTarget())
            .filter(t -> t != null && t.contains("/"))
            .findFirst().orElse(null);
        if (repo == null) {
            return new AnalysisResult(serviceId, List.of(), "Cannot determine repository name.", false);
        }

        List<String> shas = recent.stream()
            .map(s -> s.getMetadata() != null ? s.getMetadata().get("sha") : null)
            .filter(sha -> sha != null && !sha.isBlank() && !sha.equals("null"))
            .distinct()
            .limit(5)  // cap to avoid token bloat
            .collect(Collectors.toList());

        if (shas.isEmpty()) {
            return new AnalysisResult(serviceId, List.of(),
                "Commits detected but no SHAs stored — webhook may be missing commit data.", false);
        }

        // 3. Fetch diffs from GitHub.
        List<Map<String, String>> diffs = new ArrayList<>();
        for (String sha : shas) {
            Map<String, String> d = fetchDiff(repo, sha);
            if (d != null) diffs.add(d);
        }

        if (diffs.isEmpty()) {
            // No GitHub token — still provide behavioral context.
            return new AnalysisResult(serviceId, List.of(),
                buildBehavioralSummary(recent, repo, shas), true);
        }

        // 4. Call Claude for line-level analysis.
        if (!enabled) {
            return new AnalysisResult(serviceId, List.of(),
                buildBehavioralSummary(recent, repo, shas), true);
        }

        return callClaude(serviceId, repo, diffs, recent);
    }

    private Map<String, String> fetchDiff(String repo, String sha) {
    try {
        String url = "https://api.github.com/repos/" + repo + "/commits/" + sha;
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
            new java.net.URL(url).openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
        conn.setRequestProperty("Authorization", "Bearer " + this.githubToken);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);

        log.info("GitHub API call: url={} status={}", url, conn.getResponseCode());

        if (conn.getResponseCode() != 200) return null;

        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        JsonNode node = om.readTree(conn.getInputStream());

        JsonNode files = node.path("files");
        if (!files.isArray() || files.isEmpty()) return null;

        StringBuilder diff = new StringBuilder();
        String message = node.path("commit").path("message").asText("(no message)");
        String author  = node.path("commit").path("author").path("name").asText("unknown");

        for (JsonNode file : files) {
            String filename = file.path("filename").asText();
            String patch    = file.path("patch").asText("");
            int additions   = file.path("additions").asInt();
            int deletions   = file.path("deletions").asInt();
            if (patch.length() > 3000) patch = patch.substring(0, 3000) + "\n...(truncated)";
            diff.append(String.format("File: %s (+%d/-%d)\n%s\n\n",
                filename, additions, deletions, patch));
        }

        if (diff.length() == 0) return null;
        return Map.of("sha", sha, "message", message, "author", author, "diff", diff.toString());

    } catch (Exception e) {
        log.debug("Could not fetch diff for {}: {}", sha, e.getMessage());
        return null;
    }
}

    private AnalysisResult callClaude(String serviceId, String repo,
                                      List<Map<String, String>> diffs, List<SignalEntity> signals) {
        String prompt = buildPrompt(serviceId, repo, diffs, signals);

        try {
            Map<String, Object> req = Map.of(
                "model", model,
                "max_tokens", 1200,
                "messages", List.of(Map.of("role", "user", "content", prompt))
            );

            JsonNode resp = RestClient.builder()
                .baseUrl("https://api.anthropic.com/v1")
                .build()
                .post()
                .uri("/messages")
                .header("x-api-key", anthropicKey)
                .header("anthropic-version", "2023-06-01")
                .header("content-type", "application/json")
                .body(req)
                .retrieve()
                .body(JsonNode.class);

            String text = resp.path("content").get(0).path("text").asText().trim();
            return parseClaudeResponse(serviceId, text);

        } catch (Exception e) {
            log.warn("Claude API call failed: {}", e.getMessage());
            return new AnalysisResult(serviceId, List.of(),
                buildBehavioralSummary(signals, repo,
                    diffs.stream().map(d -> d.get("sha")).collect(Collectors.toList())), true);
        }
    }

    private String buildPrompt(String serviceId, String repo,
                                List<Map<String, String>> diffs, List<SignalEntity> signalList) {
        long forcePushes = signalList.stream()
            .filter(s -> s.getType() == SignalType.GITHUB_FORCE_PUSH).count();
        long afterHours  = signalList.stream()
            .filter(s -> "true".equals(s.getMetadata() != null ? s.getMetadata().get("afterHours") : null)).count();
        long total = signalList.size();

        StringBuilder commitSection = new StringBuilder();
        for (Map<String, String> d : diffs) {
            commitSection.append(String.format(
                "Commit: %s\nAuthor: %s\nMessage: %s\nDiff:\n%s\n---\n",
                d.get("sha").substring(0, 8), d.get("author"), d.get("message"), d.get("diff")
            ));
        }

        return String.format("""
            You are a senior code reviewer and security engineer analyzing commits that caused \
            an elevated risk score in a production service.

            Service: %s  (repo: %s)
            Behavioral context: %d commits in last 48h, %d force-pushes, %d after-hours commits.

            Commits to analyze:
            %s

            Return ONLY valid JSON matching this exact structure (no markdown, no explanation outside the JSON):
            {
              "summary": "2-3 sentence plain-English summary of what's happening and why it's risky",
              "findings": [
                {
                  "sha": "first 8 chars of commit sha",
                  "author": "author name",
                  "message": "commit message",
                  "file": "path/to/file.ext",
                  "lineNumber": 42,
                  "riskReason": "specific one-sentence explanation of why this line/change is risky",
                  "suggestedFix": "specific one-sentence fix the developer should make",
                  "severity": "HIGH or MEDIUM or LOW"
                }
              ]
            }

            Rules:
            - findings must be specific to actual lines in the diff, not generic advice
            - if a commit has no risky lines, omit it from findings
            - severity HIGH = security/data-loss risk; MEDIUM = reliability/maintenance; LOW = style/hygiene
            - suggestedFix must be actionable and specific to the exact code shown
            - if no specific line-level risks exist, return an empty findings array and explain in summary
            """,
            serviceId, repo, total, forcePushes, afterHours, commitSection
        );
    }

    private AnalysisResult parseClaudeResponse(String serviceId, String json) {
        try {
            // Strip any markdown code fences Claude might add.
            String clean = json.replaceAll("```json\\s*", "").replaceAll("```\\s*", "").trim();
            JsonNode root = MAPPER.readTree(clean);
            String summary = root.path("summary").asText("");
            List<CommitFinding> findings = new ArrayList<>();

            for (JsonNode f : root.path("findings")) {
                findings.add(new CommitFinding(
                    f.path("sha").asText(),
                    f.path("sha").asText().substring(0, Math.min(8, f.path("sha").asText().length())),
                    f.path("author").asText(),
                    f.path("message").asText(),
                    f.path("file").asText(),
                    f.path("lineNumber").asInt(0),
                    f.path("riskReason").asText(),
                    f.path("suggestedFix").asText(),
                    f.path("severity").asText("MEDIUM")
                ));
            }

            return new AnalysisResult(serviceId, findings, summary, true);
        } catch (Exception e) {
            log.warn("Failed to parse Claude response: {}", e.getMessage());
            return new AnalysisResult(serviceId, List.of(), json, true);
        }
    }

    private String buildBehavioralSummary(List<SignalEntity> signals, String repo, List<String> shas) {
        long forcePushes = signals.stream()
            .filter(s -> s.getType() == SignalType.GITHUB_FORCE_PUSH).count();
        long afterHours  = signals.stream()
            .filter(s -> "true".equals(s.getMetadata() != null ? s.getMetadata().get("afterHours") : null)).count();

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
            "%d commits pushed to %s in the last 48 hours", signals.size(), repo));
        if (forcePushes > 0) sb.append(String.format(", including %d force-push(es) to main", forcePushes));
        if (afterHours  > 0) sb.append(String.format(", %d after-hours", afterHours));
        sb.append(". ");
        sb.append("Connect a GitHub token (CANARY_GITHUB_TOKEN) to enable line-level code analysis.");
        sb.append("\n\nRecent commits: ").append(String.join(", ",
            shas.stream().map(s -> s.substring(0, Math.min(8, s.length()))).collect(Collectors.toList())));
        return sb.toString();
    }
}
