package dev.canary.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One point on the fleet-wide risk trend. {@code GET /fleet/trend} returns a list.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FleetTrendPoint {
    private int day;
    /** ISO date (yyyy-MM-dd). */
    private String date;
    private int median;
    private int p90;
}
