package dev.canary.backend.scoring;

import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalType;
import dev.canary.backend.repository.SignalRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rolls up the last 24 hours of signals for a service into raw feature values
 * keyed by factor id. The {@link ScoringEngine} then compares these against the
 * baseline to produce per-factor z-scores.
 *
 * Each factor has a simple, documented computation. Production systems eventually
 * swap these for learned features; the rule-based version exists so engineering
 * leaders can sanity-check every alert against the math.
 *
 * @author Saamarth Attray
 */
@Component
public class FeatureExtractor {

    private static final java.time.Duration WINDOW = java.time.Duration.ofHours(24);

    private final SignalRepository signals;

    public FeatureExtractor(SignalRepository signals) {
        this.signals = signals;
    }

    public FeatureVector extract(String tenantId, String serviceId) {
        return extract(tenantId, serviceId, Instant.now());
    }

    public FeatureVector extract(String tenantId, String serviceId, Instant now) {
        Instant from = now.minus(WINDOW);
        List<Signal> window = signals.findRange(tenantId, serviceId, from, now);

        Map<String, Double> features = new HashMap<>();
        features.put("pr_churn",        prChurn(window));
        features.put("review_depth",    reviewDepth(window));
        features.put("commit_velocity", commitVelocity(window));
        features.put("after_hours",     afterHours(window));
        features.put("oncall_load",     oncallLoad(window));
        features.put("jira_thrash",     jiraThrash(window));
        features.put("slack_sentiment", slackStress(window));

        return FeatureVector.builder()
            .tenantId(tenantId)
            .serviceId(serviceId)
            .computedAt(now)
            .features(features)
            .build();
    }

    // ─── Factor computations ─────────────────────────────────────────────

    /** Force-pushes + reopened PRs as a share of total PR activity. */
    private double prChurn(List<Signal> window) {
        long churn = window.stream().filter(s ->
            s.getType() == SignalType.GITHUB_FORCE_PUSH ||
            (s.getType() == SignalType.GITHUB_PR_OPENED &&
                "true".equals(s.getMetadata().getOrDefault("reopened", "false")))
        ).count();
        long total = window.stream().filter(s ->
            s.getType() == SignalType.GITHUB_PR_OPENED ||
            s.getType() == SignalType.GITHUB_PR_MERGED ||
            s.getType() == SignalType.GITHUB_FORCE_PUSH
        ).count();
        return total == 0 ? 0.0 : (double) churn / total;
    }

    /** Average reviewers per merged PR. Inverted later by the baseline comparison
     *  (lower depth = higher risk) — we just report the raw value. */
    private double reviewDepth(List<Signal> window) {
        long reviews = window.stream().filter(s -> s.getType() == SignalType.GITHUB_PR_REVIEW).count();
        long merged = window.stream().filter(s -> s.getType() == SignalType.GITHUB_PR_MERGED).count();
        // Invert so larger value = worse (so z-score direction is consistent with other factors).
        // depth = reviews / merged; risk-positive = 1 / depth (clamped).
        if (merged == 0) return 0.0;
        double depth = (double) reviews / merged;
        return depth == 0.0 ? 5.0 : Math.min(5.0, 1.0 / depth);
    }

    /** Commits per hour over the window. */
    private double commitVelocity(List<Signal> window) {
        long commits = window.stream().filter(s -> s.getType() == SignalType.GITHUB_COMMIT).count();
        return commits / 24.0;
    }

    /** Share of commits + messages outside 09:00-18:00 UTC. */
    private double afterHours(List<Signal> window) {
        long total = 0, off = 0;
        for (Signal s : window) {
            if (s.getType() != SignalType.GITHUB_COMMIT && s.getType() != SignalType.SLACK_MESSAGE) continue;
            total++;
            int hour = s.getTimestamp().atZone(ZoneOffset.UTC).getHour();
            if (hour < 9 || hour > 18) off++;
        }
        return total == 0 ? 0.0 : (double) off / total;
    }

    /** Incidents triggered in the window. (Per-engineer normalization is done
     *  via the baseline since each team's roster size differs.) */
    private double oncallLoad(List<Signal> window) {
        return window.stream().filter(s -> s.getType() == SignalType.PAGERDUTY_INCIDENT_TRIGGERED).count();
    }

    /** Reopened issues divided by total resolutions. */
    private double jiraThrash(List<Signal> window) {
        long reopens = window.stream().filter(s -> s.getType() == SignalType.JIRA_ISSUE_REOPENED).count();
        long resolves = window.stream().filter(s -> s.getType() == SignalType.JIRA_ISSUE_RESOLVED).count();
        if (resolves == 0) return reopens > 0 ? 1.0 : 0.0;
        return (double) reopens / resolves;
    }

    /** Stress-lexicon-tagged messages + escalations per hour. */
    private double slackStress(List<Signal> window) {
        long stress = window.stream().filter(s ->
            s.getType() == SignalType.SLACK_STRESS_INDICATOR ||
            s.getType() == SignalType.SLACK_ESCALATION
        ).count();
        return stress / 24.0;
    }
}
