package dev.canary.backend.scoring;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Definitions of the seven scoring factors, in a fixed canonical order.
 * Weights sum to 1.0 (any rounding error is absorbed by {@code on-call load}).
 *
 * To override weights per tenant, the scoring engine reads from
 * {@code TenantConfig.factorWeights} and falls back to these defaults.
 *
 * @author Saamarth Attray
 */
@Component
public class FactorCatalog {

    @Data
    @Builder
    @AllArgsConstructor
    public static class FactorDef {
        private final String id;
        private final String name;
        private final double weight;
        private final String description;
    }

    private final Map<String, FactorDef> byId = new LinkedHashMap<>();

    public FactorCatalog() {
        register("pr_churn",        "PR Churn",            0.18,
            "Force-pushes, reopened PRs, and abandoned branches as a share of PR volume.");
        register("review_depth",    "Review Depth",        0.14,
            "Reviewers per PR, review comments, change-request density vs baseline.");
        register("commit_velocity", "Commit Velocity",     0.12,
            "Commits per active contributor over the rolling window vs baseline.");
        register("after_hours",     "After-Hours Activity",0.10,
            "Commits and messages outside the team's working hours (UTC-shifted per contributor).");
        register("oncall_load",     "On-Call Load",        0.20,
            "Incidents handled per on-call engineer over the rotation window.");
        register("jira_thrash",     "Jira Reopen Rate",    0.13,
            "Issues reopened within 7 days as a share of resolved issues.");
        register("slack_sentiment", "Comms Stress",        0.13,
            "Stress-lexicon density and after-hours messaging in service channels.");
    }

    private void register(String id, String name, double weight, String desc) {
        byId.put(id, FactorDef.builder()
            .id(id).name(name).weight(weight).description(desc).build());
    }

    public FactorDef byId(String id) {
        FactorDef def = byId.get(id);
        if (def == null) throw new IllegalArgumentException("Unknown factor: " + id);
        return def;
    }

    public Map<String, FactorDef> all() {
        return Map.copyOf(byId);
    }
}
