package dev.canary.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Persisted alert record. The dashboard reads these via {@code GET /alerts}.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Alert {
    private String alertId;
    private String tenantId;
    private String serviceId;
    private String serviceName;
    private RiskBand severity;
    private int score;
    private Instant triggeredAt;
    private boolean resolved;
    private Instant resolvedAt;
    private String summary;
    private String explanation;
    private List<String> factorIds;
}
