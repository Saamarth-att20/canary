package dev.canary.backend.scoring;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Raw feature values for a service at a point in time, before scoring.
 * Values are the underlying counts/ratios; the scoring engine combines these
 * with the rolling baseline to produce z-scores and factor values.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeatureVector {
    private String tenantId;
    private String serviceId;
    private Instant computedAt;
    /** Raw feature values keyed by factor id. */
    private Map<String, Double> features;
}
