package dev.canary.backend.alert;

import com.fasterxml.jackson.databind.JsonNode;
import dev.canary.backend.model.RiskScore;
import dev.canary.backend.scoring.FactorCatalog;
import dev.canary.backend.scoring.FactorScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Generates the natural-language explanation attached to each alert.
 *
 * Calls the Claude API with the structured signal vector and asks for a 3-4
 * sentence rationale plus suggested intervention. The signal vector — not the
 * raw event stream — is what's passed to the model, both for token efficiency
 * and to keep the model grounded in the math.
 *
 * Falls back to a templated explanation if the API is unavailable so an alert
 * never blocks on the model.
 *
 * @author Saamarth Attray
 */
@Component
public class AlertExplainer {

    private static final Logger log = LoggerFactory.getLogger(AlertExplainer.class);

    private final RestClient http;
    private final FactorCatalog factors;
    private final String apiKey;
    private final String model;
    private final boolean enabled;

    public AlertExplainer(
        FactorCatalog factors,
        @Value("${canary.anthropic.api-key:}") String apiKey,
        @Value("${canary.anthropic.model:claude-sonnet-4-20250514}") String model,
        @Value("${canary.anthropic.enabled:false}") boolean enabled
    ) {
        this.factors = factors;
        this.apiKey = apiKey;
        this.model = model;
        this.enabled = enabled && !apiKey.isBlank();
        this.http = RestClient.builder()
            .baseUrl("https://api.anthropic.com/v1")
            .build();
    }

    public String explain(RiskScore score) {
        if (!enabled) return templated(score);
        try {
            return callAnthropic(score);
        } catch (Exception e) {
            log.warn("Claude API failed; using templated explanation", e);
            return templated(score);
        }
    }

    private String callAnthropic(RiskScore score) throws Exception {
        String prompt = buildPrompt(score);
        Map<String, Object> req = Map.of(
            "model", model,
            "max_tokens", 350,
            "messages", List.of(Map.of("role", "user", "content", prompt))
        );

        JsonNode resp = http.post()
            .uri("/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .body(req)
            .retrieve()
            .body(JsonNode.class);

        JsonNode content = resp.path("content");
        if (content.isArray() && content.size() > 0) {
            return content.get(0).path("text").asText().trim();
        }
        return templated(score);
    }

    private String buildPrompt(RiskScore score) {
        String factorTable = score.getFactors().stream()
            .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
            .map(this::factorLine)
            .collect(Collectors.joining("\n"));

        return String.format("""
            You are explaining an engineering risk alert to a software engineering leader.
            Be direct, factual, and specific. 3-4 sentences. No marketing language.

            Service: %s
            Overall risk: %d/100

            Top contributing factors (value 0-100, z-score from 14-day baseline):
            %s

            Write the explanation in this structure:
              1. What's elevated and by how much.
              2. The likely human cause inferred from the factor mix.
              3. One concrete intervention.
            """, score.getServiceId(), score.getOverallScore(), factorTable);
    }

    private String factorLine(FactorScore fs) {
        return String.format("  - %s: %d  (σ %+.1f)",
            factors.byId(fs.getFactorId()).getName(), fs.getValue(), fs.getZScore());
    }

    /** Deterministic fallback when the model is unavailable. */
    private String templated(RiskScore score) {
        FactorScore top = score.getFactors().stream()
            .max((a, b) -> Double.compare(a.getValue(), b.getValue()))
            .orElseThrow();
        String name = factors.byId(top.getFactorId()).getName();
        return String.format(
            "%s risk has reached %d/100. The dominant factor is %s at %.1fσ above the "
            + "14-day baseline. Review the contributing signals on the service detail page "
            + "and consider rotating reviewers or delaying high-risk deploys.",
            score.getServiceId(), score.getOverallScore(), name, top.getZScore()
        );
    }
}
