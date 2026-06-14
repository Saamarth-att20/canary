package dev.canary.backend.service;

import dev.canary.backend.alert.AlertDispatcher;
import dev.canary.backend.alert.AlertExplainer;
import dev.canary.backend.dto.AlertDto;
import dev.canary.backend.model.Alert;
import dev.canary.backend.model.RiskBand;
import dev.canary.backend.model.RiskScore;
import dev.canary.backend.repository.AlertRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import dev.canary.backend.scoring.FactorScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Owns the alert lifecycle: creation when a risk band changes for the worse,
 * deduplication, resolution, and read access for the dashboard.
 *
 * @author Saamarth Attray
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final AlertRepository alertRepo;
    private final AlertExplainer explainer;
    private final AlertDispatcher dispatcher;
    private final ServiceMetaRepository serviceRepo;

    public AlertService(
        AlertRepository alertRepo,
        AlertExplainer explainer,
        AlertDispatcher dispatcher,
        ServiceMetaRepository serviceRepo
    ) {
        this.alertRepo = alertRepo;
        this.explainer = explainer;
        this.dispatcher = dispatcher;
        this.serviceRepo = serviceRepo;
    }

    /**
     * Evaluate a freshly-computed score against existing alerts and either open,
     * upgrade, or auto-resolve as appropriate.
     */
    public void evaluate(RiskScore score) {
        RiskBand band = RiskBand.of(score.getOverallScore());
        List<Alert> existing = alertRepo.findOpen(score.getTenantId(), score.getServiceId());

        // Auto-resolve open alerts when the score drops back below WATCH.
        if (band == RiskBand.CALM && !existing.isEmpty()) {
            existing.forEach(a -> {
                a.setResolved(true);
                a.setResolvedAt(Instant.now());
                alertRepo.save(a);
                log.info("Auto-resolved alert {} for service {}", a.getAlertId(), score.getServiceId());
            });
            return;
        }

        // No alert for CALM; otherwise dedupe by band — only open a new one if the
        // band changed (CALM→WATCH, WATCH→ALARM, or reopened from resolved).
        if (band == RiskBand.CALM) return;
        boolean alreadyAtThisBand = existing.stream()
            .anyMatch(a -> a.getSeverity() == band);
        if (alreadyAtThisBand) return;

        String explanation = explainer.explain(score);
        List<String> topFactorIds = score.getFactors().stream()
            .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
            .limit(3)
            .map(FactorScore::getFactorId)
            .collect(Collectors.toList());

        String serviceName = serviceRepo.findOne(score.getTenantId(), score.getServiceId())
            .map(s -> s.getName())
            .orElse(score.getServiceId());

        Alert alert = Alert.builder()
            .alertId(UUID.randomUUID().toString())
            .tenantId(score.getTenantId())
            .serviceId(score.getServiceId())
            .serviceName(serviceName)
            .severity(band)
            .score(score.getOverallScore())
            .triggeredAt(Instant.now())
            .resolved(false)
            .summary(buildSummary(score))
            .explanation(explanation)
            .factorIds(topFactorIds)
            .build();

        alertRepo.save(alert);
        dispatcher.dispatch(alert);
        log.info("Opened {} alert for service {} at score {}", band, score.getServiceId(), score.getOverallScore());
    }

    public List<AlertDto> recent(String tenantId, int limit) {
        return alertRepo.findRecent(tenantId, limit).stream()
            .map(this::toDto)
            .collect(Collectors.toList());
    }

    private String buildSummary(RiskScore score) {
        FactorScore top = score.getFactors().stream()
            .max((a, b) -> Double.compare(a.getValue(), b.getValue()))
            .orElseThrow();
        return String.format(
            "%s spiking %.1fσ above 14-day baseline",
            top.getFactorId(), top.getZScore()
        );
    }

    private AlertDto toDto(Alert a) {
        return AlertDto.builder()
            .id(a.getAlertId())
            .serviceId(a.getServiceId())
            .service(a.getServiceName())
            .severity(a.getSeverity())
            .score(a.getScore())
            .triggeredAt(a.getTriggeredAt())
            .resolved(a.isResolved())
            .summary(a.getSummary())
            .explanation(a.getExplanation())
            .factors(a.getFactorIds())
            .build();
    }
}
