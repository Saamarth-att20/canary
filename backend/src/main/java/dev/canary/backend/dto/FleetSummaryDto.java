package dev.canary.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Top-of-dashboard fleet rollup. Serialized as JSON for {@code GET /fleet/summary}.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FleetSummaryDto {
    private int totalServices;
    private int alarmCount;
    private int watchCount;
    private int calmCount;
    private int medianRisk;
    private int p90Risk;
    private int predictedIncidents72h;
    private long signalsIngestedToday;
    private Instant lastIngestion;
}
