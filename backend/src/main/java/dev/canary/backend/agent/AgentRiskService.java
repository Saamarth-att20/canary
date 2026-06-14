package dev.canary.backend.agent;

import dev.canary.backend.model.RiskScore;
import dev.canary.backend.repository.RiskScoreRepository;
import dev.canary.backend.scoring.BaselineService;
import dev.canary.backend.scoring.FactorCatalog;
import dev.canary.backend.scoring.FeatureExtractor;
import dev.canary.backend.scoring.ScoringEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Agent-facing risk query. Uses the existing ScoringEngine/FeatureExtractor/BaselineService
 * pipeline — identical to ScoringScheduler but called on-demand for agent queries.
 * @author Saamarth Attray
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentRiskService {

    private final ScoringEngine       scoringEngine;
    private final FeatureExtractor    featureExtractor;
    private final BaselineService     baselineService;
    private final RiskScoreRepository scoreRepo;
    private final FactorCatalog       factorCatalog;

    @Transactional(readOnly = true)
    public RiskResponse score(String tenantId, String serviceId) {
        Instant now = Instant.now();

        // Use the same pipeline as ScoringScheduler
        var features = featureExtractor.extract(tenantId, serviceId, now);
        var baseline = baselineService.forService(tenantId, serviceId);
        RiskScore current = scoringEngine.score(features, baseline);

        // Trend: compare current score to 24h-ago score
        String trend = computeTrend(tenantId, serviceId, current.getOverallScore(), now);

        // Build factor details from FactorScore list
        List<RiskResponse.FactorDetail> factors = current.getFactors().stream()
            .map(fs -> {
                var def = factorCatalog.byId(fs.getFactorId());
                double weighted = fs.getValue() * def.getWeight();
                return new RiskResponse.FactorDetail(
                    fs.getFactorId(), fs.getValue(), Math.round(weighted * 100.0) / 100.0,
                    "z-score: " + fs.getZScore()
                );
            })
            .sorted(Comparator.comparingDouble(RiskResponse.FactorDetail::weighted).reversed())
            .toList();

        String topRisk = factors.isEmpty() ? null : factors.get(0).name();
        double score   = current.getOverallScore();

        log.debug("Agent risk: tenant={} service={} score={} band={}", tenantId, serviceId, score, RiskResponse.bandFor(score));

        return new RiskResponse(serviceId, score, RiskResponse.bandFor(score),
            RiskResponse.recommendationFor(score, topRisk), factors, topRisk,
            trend, now, RiskResponse.agentHintFor(score, topRisk));
    }

    @Transactional(readOnly = true)
    public List<RiskResponse> scoreFleet(String tenantId, List<String> serviceIds) {
        return serviceIds.stream()
            .map(id -> score(tenantId, id))
            .sorted(Comparator.comparingDouble(RiskResponse::score).reversed())
            .toList();
    }

    private String computeTrend(String tenantId, String serviceId, int currentScore, Instant now) {
        try {
            Instant priorStart = now.minus(48, ChronoUnit.HOURS);
            Instant priorEnd   = now.minus(24, ChronoUnit.HOURS);
            Optional<RiskScore> prior = scoreRepo.findRange(tenantId, serviceId, priorStart, priorEnd)
                .stream().max(Comparator.comparing(RiskScore::getComputedAt));
            if (prior.isEmpty()) return "UNKNOWN";
            double delta = currentScore - prior.get().getOverallScore();
            if (delta > 5.0)  return "WORSENING";
            if (delta < -5.0) return "IMPROVING";
            return "STABLE";
        } catch (Exception e) {
            log.warn("Trend failed for {}/{}: {}", tenantId, serviceId, e.getMessage());
            return "UNKNOWN";
        }
    }
}
