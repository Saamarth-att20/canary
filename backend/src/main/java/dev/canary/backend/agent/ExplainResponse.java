package dev.canary.backend.agent;

import java.time.Instant;
import java.util.List;

/**
 * Agent-facing explain response. Contains Claude-generated narrative + action recommendations.
 * @author Saamarth Attray
 */
public record ExplainResponse(
    String serviceId, double score, String band, String narrative,
    List<String> rootCauses, List<String> immediateActions,
    List<String> agentActions, String confidenceNote,
    boolean aiGenerated, Instant computedAt
) {
    public static ExplainResponse fromRisk(RiskResponse risk) {
        List<String> rootCauses = risk.factors().stream()
            .filter(f -> f.weighted() > 5.0)
            .map(f -> f.name().replace('_', ' ') + ": " + f.evidence())
            .toList();

        List<String> immediateActions = switch (risk.band()) {
            case "ALARM" -> List.of(
                "Reduce on-call load — no new incident assignments",
                "Freeze non-critical deployments for 24 hours",
                "Alert team lead via Slack"
            );
            case "WATCH" -> List.of(
                "Monitor " + (risk.topRisk() != null ? risk.topRisk().replace('_', ' ') : "key signals") + " hourly",
                "Defer non-critical work for 12 hours"
            );
            default -> List.of("No immediate action required.");
        };

        List<String> agentActions = switch (risk.band()) {
            case "ALARM" -> List.of("DEFER_INCIDENT", "POST_SLACK_ALERT", "PAGE_ONCALL");
            case "WATCH" -> List.of("POST_SLACK_ALERT");
            default      -> List.of();
        };

        int factorCount = risk.factors().size();
        String confidence = factorCount >= 5 ? "High confidence — all factors active."
            : factorCount >= 3 ? "Medium confidence — " + factorCount + " of 7 factors have data."
            : "Low confidence — limited signal data.";

        String narrative = risk.recommendation() + " "
            + (risk.trendDirection().equals("WORSENING") ? "Trend is worsening — act before this reaches critical."
            : risk.trendDirection().equals("IMPROVING")  ? "Trend improving — current interventions working."
            : "Trend is stable.");

        return new ExplainResponse(risk.serviceId(), risk.score(), risk.band(), narrative,
            rootCauses.isEmpty() ? List.of("Insufficient signal data to identify specific causes.") : rootCauses,
            immediateActions, agentActions, confidence, false, Instant.now());
    }
}
