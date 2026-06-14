package dev.canary.backend.agent;

import java.time.Instant;
import java.util.List;

/**
 * Agent-facing risk response. Structured for LLM reasoning chains.
 * @author Saamarth Attray
 */
public record RiskResponse(
    String serviceId, double score, String band, String recommendation,
    List<FactorDetail> factors, String topRisk, String trendDirection,
    Instant computedAt, String agentHint
) {
    public record FactorDetail(String name, double score, double weighted, String evidence) {}

    public static String bandFor(double s) {
        if (s >= 70.0) return "ALARM";
        if (s >= 40.0) return "WATCH";
        return "CALM";
    }

    public static String agentHintFor(double s, String topRisk) {
        if (s >= 70.0) return switch (topRisk != null ? topRisk : "") {
            case "oncall_load"   -> "ALARM: on-call overloaded. Consider DEFER_INCIDENT or PAGE_ONCALL.";
            case "pr_churn"      -> "ALARM: PR churn high. Consider DEFER_INCIDENT to reduce merge pressure.";
            case "review_depth"  -> "ALARM: reviews shallow. Consider REASSIGN_PR until quality recovers.";
            case "comms_stress"  -> "ALARM: comms stress high. Consider POST_SLACK_ALERT to team lead.";
            case "after_hours"   -> "ALARM: after-hours activity high. Consider DEFER_INCIDENT.";
            default              -> "ALARM: score above 70. Consider PAGE_ONCALL or DEFER_INCIDENT.";
        };
        if (s >= 40.0) return "WATCH: elevated but not critical. Monitor closely. No immediate action required.";
        return "CALM: team healthy. No action needed.";
    }

    public static String recommendationFor(double s, String topRisk) {
        if (s >= 70.0) return "Risk is critical. Reduce team load before merging further changes.";
        if (s >= 40.0) return "Risk elevated. Watch " + (topRisk != null ? topRisk.replace('_', ' ') : "key signals") + " closely.";
        return "Team health looks good. Continue normal operations.";
    }
}
