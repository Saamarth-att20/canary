package dev.canary.backend.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Calls Claude to generate narrative explanations of risk scores.
 * Falls back to rule-based ExplainResponse.fromRisk() if Anthropic is unavailable.
 * Uses same config keys as CommitRiskAnalyzer.
 * @author Saamarth Attray
 */
@Slf4j
@Service
public class AgentExplainService {

    private static final String ANTHROPIC_URL     = "https://api.anthropic.com/v1/messages";
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final int    MAX_TOKENS        = 800;
    private static final ObjectMapper MAPPER      = new ObjectMapper();

    private final AgentRiskService agentRiskService;
    private final String anthropicKey;
    private final String model;
    private final boolean enabled;

    public AgentExplainService(
            AgentRiskService agentRiskService,
            @Value("${canary.anthropic.api-key:}") String anthropicKey,
            @Value("${canary.anthropic.model:claude-sonnet-4-6}") String model,
            @Value("${canary.anthropic.enabled:true}") boolean enabled) {
        this.agentRiskService = agentRiskService;
        this.anthropicKey     = anthropicKey;
        this.model            = model;
        this.enabled          = enabled && !anthropicKey.isBlank();
        log.info("AgentExplainService: anthropic={} model={}", this.enabled ? "enabled" : "disabled", model);
    }

    public ExplainResponse explain(String tenantId, String serviceId) {
        RiskResponse risk = agentRiskService.score(tenantId, serviceId);
        if (!enabled) return ExplainResponse.fromRisk(risk);
        try { return callClaude(risk); }
        catch (Exception e) {
            log.warn("Anthropic call failed for {}/{}, falling back: {}", tenantId, serviceId, e.getMessage());
            return ExplainResponse.fromRisk(risk);
        }
    }

    private ExplainResponse callClaude(RiskResponse risk) throws IOException {
        String prompt = buildPrompt(risk);
        String body   = MAPPER.writeValueAsString(Map.of(
            "model", model, "max_tokens", MAX_TOKENS,
            "system", buildSystemPrompt(),
            "messages", List.of(Map.of("role", "user", "content", prompt))
        ));

        HttpURLConnection conn = (HttpURLConnection) URI.create(ANTHROPIC_URL).toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(5_000);
        conn.setReadTimeout(20_000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-api-key", anthropicKey);
        conn.setRequestProperty("anthropic-version", ANTHROPIC_VERSION);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
        }

        int status = conn.getResponseCode();
        var stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String responseBody = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        conn.disconnect();

        if (status >= 400) throw new IOException("Anthropic error " + status + ": " + responseBody);

        JsonNode root    = MAPPER.readTree(responseBody);
        String   text    = root.path("content").get(0).path("text").asText();
        text = text.replaceAll("(?s)```json\\s*", "").replaceAll("(?s)```\\s*", "").trim();
        JsonNode parsed  = MAPPER.readTree(text);

        return new ExplainResponse(
            risk.serviceId(), risk.score(), risk.band(),
            parsed.path("narrative").asText(risk.recommendation()),
            toList(parsed.path("rootCauses")),
            toList(parsed.path("immediateActions")),
            toList(parsed.path("agentActions")),
            parsed.path("confidenceNote").asText("Confidence unknown."),
            true, Instant.now()
        );
    }

    private String buildSystemPrompt() {
        return """
            You are Canary, an AI analyzing engineering team health signals.
            Respond ONLY with a JSON object — no markdown, no preamble:
            {"narrative":"2-4 sentences","rootCauses":["..."],"immediateActions":["..."],
             "agentActions":["PAGE_ONCALL|DEFER_INCIDENT|REASSIGN_PR|OPEN_JIRA_TICKET|POST_SLACK_ALERT"],
             "confidenceNote":"one sentence"}
            CALM band = empty agentActions array.
            """;
    }

    private String buildPrompt(RiskResponse risk) {
        String factors = risk.factors().stream()
            .map(f -> "  - " + f.name() + ": " + f.weighted() + " (" + f.evidence() + ")")
            .collect(Collectors.joining("\n"));
        return String.format("Service: %s\nScore: %.1f\nBand: %s\nTrend: %s\nTop: %s\n\nFactors:\n%s",
            risk.serviceId(), risk.score(), risk.band(), risk.trendDirection(),
            risk.topRisk() != null ? risk.topRisk() : "none", factors);
    }

    private List<String> toList(JsonNode node) {
        if (!node.isArray()) return List.of();
        return MAPPER.convertValue(node, MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
    }
}
