package dev.canary.backend.dto;

import dev.canary.backend.model.RiskBand;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Service-level risk view. The frontend renders cards and the detail page from this.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceRiskDto {
    private String id;
    private String name;
    private String team;
    private int score;
    private RiskBand band;
    /** Change vs 7 days ago (positive = risk rising). */
    private int delta;
    private String topFactor;
    private List<FactorDto> factors;
    private List<TrendPoint> trend;
    private List<HourlyActivityPoint> hourly;
    private Instant lastUpdated;
}
