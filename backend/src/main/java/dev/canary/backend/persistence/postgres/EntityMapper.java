package dev.canary.backend.persistence.postgres;

import dev.canary.backend.model.Alert;
import dev.canary.backend.model.RiskScore;
import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.model.Signal;
import dev.canary.backend.persistence.entity.AlertEntity;
import dev.canary.backend.persistence.entity.RiskScoreEntity;
import dev.canary.backend.persistence.entity.ServiceEntity;
import dev.canary.backend.persistence.entity.SignalEntity;

/**
 * Converts between persistence entities and domain models. Kept as a small static
 * utility so the domain layer never imports JPA types and vice versa.
 *
 * @author Saamarth Attray
 */
final class EntityMapper {

    private EntityMapper() {}

    // ─── Signal ──────────────────────────────────────────────────────

    static SignalEntity toEntity(Signal s) {
        return SignalEntity.builder()
            .signalId(s.getSignalId())
            .tenantId(s.getTenantId())
            .serviceId(s.getServiceId())
            .source(s.getSource())
            .type(s.getType())
            .actor(s.getActor())
            .target(s.getTarget())
            .timestamp(s.getTimestamp())
            .metadata(s.getMetadata())
            .build();
    }

    static Signal toModel(SignalEntity e) {
        return Signal.builder()
            .signalId(e.getSignalId())
            .tenantId(e.getTenantId())
            .serviceId(e.getServiceId())
            .source(e.getSource())
            .type(e.getType())
            .actor(e.getActor())
            .target(e.getTarget())
            .timestamp(e.getTimestamp())
            .metadata(e.getMetadata())
            .build();
    }

    // ─── RiskScore ───────────────────────────────────────────────────

    static RiskScoreEntity toEntity(RiskScore r) {
        String id = r.getTenantId() + "#" + r.getServiceId() + "#" + r.getComputedAt().toEpochMilli();
        return RiskScoreEntity.builder()
            .id(id)
            .tenantId(r.getTenantId())
            .serviceId(r.getServiceId())
            .computedAt(r.getComputedAt())
            .overallScore(r.getOverallScore())
            .factors(r.getFactors())
            .build();
    }

    static RiskScore toModel(RiskScoreEntity e) {
        return RiskScore.builder()
            .tenantId(e.getTenantId())
            .serviceId(e.getServiceId())
            .computedAt(e.getComputedAt())
            .overallScore(e.getOverallScore())
            .factors(e.getFactors())
            .build();
    }

    // ─── ServiceMeta ─────────────────────────────────────────────────

    static ServiceEntity toEntity(ServiceMeta m) {
        return ServiceEntity.builder()
            .tenantId(m.getTenantId())
            .serviceId(m.getServiceId())
            .name(m.getName())
            .team(m.getTeam())
            .description(m.getDescription())
            .build();
    }

    static ServiceMeta toModel(ServiceEntity e) {
        return ServiceMeta.builder()
            .tenantId(e.getTenantId())
            .serviceId(e.getServiceId())
            .name(e.getName())
            .team(e.getTeam())
            .description(e.getDescription())
            .build();
    }

    // ─── Alert ───────────────────────────────────────────────────────

    static AlertEntity toEntity(Alert a) {
        return AlertEntity.builder()
            .alertId(a.getAlertId())
            .tenantId(a.getTenantId())
            .serviceId(a.getServiceId())
            .serviceName(a.getServiceName())
            .severity(a.getSeverity())
            .score(a.getScore())
            .triggeredAt(a.getTriggeredAt())
            .resolved(a.isResolved())
            .resolvedAt(a.getResolvedAt())
            .summary(a.getSummary())
            .explanation(a.getExplanation())
            .factorIds(a.getFactorIds())
            .build();
    }

    static Alert toModel(AlertEntity e) {
        return Alert.builder()
            .alertId(e.getAlertId())
            .tenantId(e.getTenantId())
            .serviceId(e.getServiceId())
            .serviceName(e.getServiceName())
            .severity(e.getSeverity())
            .score(e.getScore())
            .triggeredAt(e.getTriggeredAt())
            .resolved(e.isResolved())
            .resolvedAt(e.getResolvedAt())
            .summary(e.getSummary())
            .explanation(e.getExplanation())
            .factorIds(e.getFactorIds())
            .build();
    }
}
