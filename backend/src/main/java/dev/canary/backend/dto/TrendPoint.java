package dev.canary.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One day on a service's risk trend.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrendPoint {
    private int day;
    /** ISO date (yyyy-MM-dd). */
    private String date;
    private int risk;
}
