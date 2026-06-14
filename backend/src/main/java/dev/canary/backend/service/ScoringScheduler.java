package dev.canary.backend.service;

import dev.canary.backend.model.RiskScore;
import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.repository.RiskScoreRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import dev.canary.backend.scoring.BaselineService;
import dev.canary.backend.scoring.FeatureExtractor;
import dev.canary.backend.scoring.FeatureVector;
import dev.canary.backend.scoring.ScoringEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Drives the periodic scoring pass.
 *
 * Every 5 minutes:
 *   1. List every tenant × service.
 *   2. Extract a fresh feature vector for each.
 *   3. Fetch the cached baseline.
 *   4. Score, persist, and let {@link AlertService} evaluate.
 *
 * In production the scheduler is replaced by a Lambda triggered from EventBridge
 * so it scales horizontally without leader election concerns. The shape is identical.
 *
 * @author Saamarth Attray
 */
@Component
public class ScoringScheduler {

    private static final Logger log = LoggerFactory.getLogger(ScoringScheduler.class);

    private final ServiceMetaRepository services;
    private final FeatureExtractor extractor;
    private final BaselineService baselines;
    private final ScoringEngine engine;
    private final RiskScoreRepository scoreRepo;
    private final AlertService alerts;
    private final TenantDirectory tenants;

    public ScoringScheduler(
        ServiceMetaRepository services,
        FeatureExtractor extractor,
        BaselineService baselines,
        ScoringEngine engine,
        RiskScoreRepository scoreRepo,
        AlertService alerts,
        TenantDirectory tenants
    ) {
        this.services = services;
        this.extractor = extractor;
        this.baselines = baselines;
        this.engine = engine;
        this.scoreRepo = scoreRepo;
        this.alerts = alerts;
        this.tenants = tenants;
    }

    /** Runs on a configurable interval. First run is 30s after startup so seed data lands first.
     *  Default 5 min; override with canary.scoring.interval-ms (e.g. 20000 for demos). */
    @Scheduled(initialDelayString = "${canary.scoring.initial-delay-ms:30000}",
               fixedDelayString = "${canary.scoring.interval-ms:300000}")
    public void scoreAll() {
        long start = System.currentTimeMillis();
        int scored = 0;
        for (String tenantId : tenants.allTenants()) {
            List<ServiceMeta> tenantServices = services.findAllForTenant(tenantId);
            for (ServiceMeta svc : tenantServices) {
                try {
                    FeatureVector vec = extractor.extract(tenantId, svc.getServiceId());
                    RiskScore score = engine.score(vec, baselines.forService(tenantId, svc.getServiceId()));
                    scoreRepo.save(score);
                    alerts.evaluate(score);
                    scored++;
                } catch (Exception e) {
                    log.error("Scoring failed for {}/{}", tenantId, svc.getServiceId(), e);
                }
            }
        }
        if (scored > 0) {
            log.info("Scored {} services in {}ms", scored, System.currentTimeMillis() - start);
        }
    }
}
